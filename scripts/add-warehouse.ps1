<#
.SYNOPSIS
    Adds one complete warehouse to the OLTP database.

.DESCRIPTION
    One warehouse is one TPC-C scale unit: 30,000 customers, 30,000 orders with their lines and 100,000 stock rows.
    The data comes from database\enrichment\03_add_warehouse.sql.

    Only the OLTP database changes. Start the ETL run on the ETL page of the portal afterwards
    (http://localhost:3000): an incremental run moves only the new orders, a full run loads everything again.

.PARAMETER BatchDays
    Over how many days after the newest order the orders of the new warehouse are spread.

.EXAMPLE
    .\scripts\add-warehouse.ps1
#>
param(
    [int]$BatchDays = 30
)

$root = Resolve-Path (Join-Path $PSScriptRoot '..')

# Docker writes its progress to stderr, so the exit code decides whether the load worked.
Push-Location $root
docker compose run --build --rm -e SEED_MODE=warehouse -e BATCH_DAYS=$BatchDays oltp-seed
$exitCode = $LASTEXITCODE
Pop-Location
if ($exitCode -ne 0) { throw 'The warehouse could not be added.' }

Write-Host ''
Write-Host 'The OLTP database is ready. Start an ETL run in the portal: http://localhost:3000'
