<#
.SYNOPSIS
    Loads a new batch of orders end to end and prints how the analyses change.

.DESCRIPTION
    One round of the periodic load:
      1. reads the revenue, the segments and the clusters as they are now,
      2. runs a new TPC-C workload on the OLTP database and dates its orders after the existing ones
         (SEED_MODE=batch of the oltp-seed container),
      3. runs an incremental ETL run, which moves only the new orders into the star schema,
      4. runs the segmentation again (RFM scores, segments, K-Means),
      5. prints the numbers before and after, with the duration of every step.

    The system must be running (scripts\start-local.ps1). Repeat the script to add more batches; every round
    appends to the data of the earlier ones. Open the segments page afterwards to see the same change in the portal.

.PARAMETER BatchSeconds
    How long the TPC-C workload runs. More seconds mean more new orders.

.PARAMETER BatchDays
    Over how many days after the newest order the new orders are spread.

.PARAMETER AdminPassword
    Password of the administrator account.

.EXAMPLE
    .\scripts\periodic-load-demo.ps1 -BatchSeconds 90 -BatchDays 30
#>
param(
    [int]$BatchSeconds = 60,
    [int]$BatchDays = 30,
    [string]$AdminPassword = 'Admin-Local-2026'
)

$ErrorActionPreference = 'Stop'
$root = Resolve-Path (Join-Path $PSScriptRoot '..')

function Invoke-Api($method, $url, $body = $null) {
    $headers = @{ Authorization = "Bearer $script:token" }
    if ($null -ne $body) {
        return Invoke-RestMethod -Method $method -Uri $url -Headers $headers -ContentType 'application/json' -Body ($body | ConvertTo-Json)
    }
    return Invoke-RestMethod -Method $method -Uri $url -Headers $headers
}

function Wait-ForRun($getUrl, $isDone, $label) {
    $watch = [Diagnostics.Stopwatch]::StartNew()
    while ($true) {
        Start-Sleep -Seconds 3
        $state = Invoke-Api GET $getUrl
        if (& $isDone $state) { break }
        Write-Host ("  {0} running... {1:n0} s" -f $label, $watch.Elapsed.TotalSeconds)
    }
    return @{ State = $state; Seconds = $watch.Elapsed.TotalSeconds }
}

function Read-Snapshot {
    $overview = Invoke-Api GET 'http://localhost:8083/api/analytics/overview'
    $segments = Invoke-Api GET 'http://localhost:8084/api/segmentation/segments'
    $clusters = Invoke-Api GET 'http://localhost:8084/api/segmentation/clusters'
    return @{ Overview = $overview; Segments = $segments; Clusters = $clusters }
}

$login = Invoke-RestMethod -Method Post -Uri 'http://localhost:9000/auth/login' -ContentType 'application/json' `
    -Body (@{ username = 'admin'; password = $AdminPassword } | ConvertTo-Json)
$script:token = $login.access_token

Write-Host '1/5 Reading the numbers before the batch...'
$before = Read-Snapshot

Write-Host "2/5 Running a new TPC-C workload for $BatchSeconds seconds and dating its orders over $BatchDays days..."
$loadWatch = [Diagnostics.Stopwatch]::StartNew()
# Docker writes its progress to stderr, so the exit code decides whether the load worked.
$ErrorActionPreference = 'Continue'
Push-Location $root
docker compose run --rm -e SEED_MODE=batch -e BATCH_SECONDS=$BatchSeconds -e BATCH_DAYS=$BatchDays oltp-seed
if ($LASTEXITCODE -ne 0) { Pop-Location; throw 'The batch load failed.' }
Pop-Location
$ErrorActionPreference = 'Stop'
$loadSeconds = $loadWatch.Elapsed.TotalSeconds

Write-Host '3/5 Moving the new orders into the warehouse (incremental ETL run)...'
$etl = Invoke-Api POST 'http://localhost:8081/api/etl/runs' @{ runType = 'INCREMENTAL' }
$etlResult = Wait-ForRun "http://localhost:8081/api/etl/runs/$($etl.id)" { param($s) $s.run.status -ne 'RUNNING' } 'ETL'
if ($etlResult.State.run.status -ne 'SUCCESS') { throw "The ETL run failed: $($etlResult.State.run.errorMessage)" }

Write-Host '4/5 Running the segmentation (RFM scores and K-Means)...'
$seg = Invoke-Api POST 'http://localhost:8084/api/segmentation/runs'
$segResult = Wait-ForRun "http://localhost:8084/api/segmentation/runs/$($seg.id)" { param($s) $s.run.status -ne 'RUNNING' } 'Segmentation'
if ($segResult.State.run.status -ne 'SUCCESS') { throw "The segmentation failed: $($segResult.State.run.errorMessage)" }

Write-Host '5/5 Reading the numbers after the batch...'
$after = Read-Snapshot
$comparison = Invoke-Api GET 'http://localhost:8084/api/segmentation/comparison'

Write-Host ''
Write-Host '=== Durations ==='
"{0,-34}{1,10:n1} s" -f 'TPC-C workload and enrichment', $loadSeconds
foreach ($step in $etlResult.State.steps) {
    "{0,-34}{1,10:n1} s   ({2:n0} rows loaded)" -f ('ETL: ' + $step.stepName), ($step.durationMs / 1000), $step.rowsLoaded
}
"{0,-34}{1,10:n1} s   ({2:n0} rows read)" -f 'ETL run in total', $etlResult.Seconds, $etlResult.State.run.rowsRead
"{0,-34}{1,10:n1} s   ({2:n0} customers scored)" -f 'Segmentation', $segResult.Seconds, $segResult.State.run.customersScored

Write-Host ''
Write-Host '=== Warehouse totals ==='
"{0,-14}{1,18:n0}{2,18:n0}" -f 'Orders', $before.Overview.orders, $after.Overview.orders
"{0,-14}{1,18:n0}{2,18:n0}" -f 'Revenue', $before.Overview.revenue, $after.Overview.revenue
"{0,-14}{1,18:n0}{2,18:n0}" -f 'Customers', $before.Overview.customers, $after.Overview.customers

Write-Host ''
Write-Host '=== RFM segments (customers) ==='
"{0,-22}{1,12}{2,12}{3,10}" -f 'Segment', 'Before', 'After', 'Change'
$names = @($before.Segments.segment) + @($after.Segments.segment) | Select-Object -Unique
foreach ($name in $names) {
    $old = ($before.Segments | Where-Object { $_.segment -eq $name }).customers
    $new = ($after.Segments | Where-Object { $_.segment -eq $name }).customers
    "{0,-22}{1,12:n0}{2,12:n0}{3,10:+#,0;-#,0;0}" -f $name, [long]$old, [long]$new, ([long]$new - [long]$old)
}

Write-Host ''
Write-Host "=== K-Means clusters (k = $($before.Clusters.chosenK) before, $($after.Clusters.chosenK) after) ==="
"{0,-24}{1,12}{2,12}{3,14}{4,14}" -f 'Cluster', 'Before', 'After', 'Avg. spend before', 'Avg. spend after'
$labels = @($before.Clusters.clusters.label) + @($after.Clusters.clusters.label) | Select-Object -Unique
foreach ($label in $labels) {
    $old = $before.Clusters.clusters | Where-Object { $_.label -eq $label }
    $new = $after.Clusters.clusters | Where-Object { $_.label -eq $label }
    "{0,-24}{1,12:n0}{2,12:n0}{3,14:n0}{4,14:n0}" -f $label, [long]$old.customers, [long]$new.customers, [decimal]$old.averageMonetary, [decimal]$new.averageMonetary
}

Write-Host ''
Write-Host '=== RFM segments against K-Means ==='
"Customers in a different segment than their cluster's main segment: {0:n0} of {1:n0} ({2:p1})" -f `
    $comparison.disagreeing, $comparison.customers, ($comparison.disagreeing / [math]::Max(1, $comparison.customers))
"Adjusted Rand index {0:n3}, normalized mutual information {1:n3}, silhouette {2:n3}" -f `
    $comparison.adjustedRand, $comparison.normalizedMutualInfo, $comparison.silhouette
Write-Host ''
Write-Host 'The same change is on the segments page of the portal (http://localhost:3000).'
