package edu.yildiz.ecommerce.segmentation.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

import edu.yildiz.ecommerce.segmentation.algorithm.ClusterAgreement;
import edu.yildiz.ecommerce.segmentation.model.ClusterOverview;
import edu.yildiz.ecommerce.segmentation.model.ClusterProfile;
import edu.yildiz.ecommerce.segmentation.model.ClusterView;
import edu.yildiz.ecommerce.segmentation.model.CustomerQuery;
import edu.yildiz.ecommerce.segmentation.model.CustomerRow;
import edu.yildiz.ecommerce.segmentation.model.PageResult;
import edu.yildiz.ecommerce.segmentation.model.ClusterChange;
import edu.yildiz.ecommerce.segmentation.model.RunChanges;
import edu.yildiz.ecommerce.segmentation.model.RunSummary;
import edu.yildiz.ecommerce.segmentation.model.ScoreDimension;
import edu.yildiz.ecommerce.segmentation.model.ScoreGrid;
import edu.yildiz.ecommerce.segmentation.model.SegmentChange;
import edu.yildiz.ecommerce.segmentation.model.SegmentClusterCount;
import edu.yildiz.ecommerce.segmentation.model.SegmentComparison;
import edu.yildiz.ecommerce.segmentation.model.SegmentHistoryRow;
import edu.yildiz.ecommerce.segmentation.model.SegmentSummary;
import edu.yildiz.ecommerce.segmentation.model.SegmentationRun;
import edu.yildiz.ecommerce.segmentation.repository.CustomerSegmentRepository;
import edu.yildiz.ecommerce.segmentation.repository.SegmentationRunRepository;
import edu.yildiz.ecommerce.segmentation.rfm.RfmSegments;
import org.springframework.stereotype.Service;

/**
 * Answers the dashboard reads. The segment table holds the state of the latest run that changed it; the clusters
 * and the elbow curve belong to the latest successful run. Without a successful run the answers are empty.
 */
@Service
public class SegmentationReadService {

    private final SegmentationRunRepository runs;
    private final CustomerSegmentRepository customers;

    public SegmentationReadService(SegmentationRunRepository runs, CustomerSegmentRepository customers) {
        this.runs = runs;
        this.customers = customers;
    }

    public List<SegmentSummary> segments() {
        return hasSuccessfulRun() ? customers.findSegments() : List.of();
    }

    /** The heat map of two scores. Without a successful run the map is empty. */
    public ScoreGrid rfmGrid(ScoreDimension rows, ScoreDimension columns) {
        if (rows == columns) {
            throw new IllegalArgumentException("The rows and the columns of a heat map need two different scores");
        }
        return hasSuccessfulRun() ? customers.findScoreGrid(rows, columns) : new ScoreGrid(rows, columns, 0, 0, List.of());
    }

    /**
     * The RFM segments against the clusters of the latest run, with the agreement measures. The segments follow the
     * rule order and the clusters their number, so the table always has the same shape.
     */
    public SegmentComparison comparison() {
        Optional<SegmentationRun> latest = runs.findLatestSuccessful();
        if (latest.isEmpty()) {
            return new SegmentComparison(List.of(), List.of(), new long[0][0], List.of(), 0, 0, 0, 0, 0, 0, 0, null);
        }
        long runId = latest.get().id();
        List<ClusterProfile> profiles = runs.findClusters(runId);
        List<SegmentClusterCount> pairs = customers.findSegmentClusterCounts();

        List<String> segments = RfmSegments.segmentNames().stream()
                .filter(name -> pairs.stream().anyMatch(pair -> pair.segment().equals(name)))
                .toList();
        List<SegmentComparison.ClusterRef> clusters = profiles.stream()
                .map(profile -> new SegmentComparison.ClusterRef(profile.clusterId(), profile.label()))
                .toList();
        long[][] counts = new long[segments.size()][clusters.size()];
        for (SegmentClusterCount pair : pairs) {
            int row = segments.indexOf(pair.segment());
            int column = indexOfCluster(clusters, pair.clusterId());
            if (row >= 0 && column >= 0) {
                counts[row][column] = pair.customers();
            }
        }
        List<String> dominant = new ArrayList<>();
        for (int column = 0; column < clusters.size(); column++) {
            int best = 0;
            for (int row = 1; row < segments.size(); row++) {
                if (counts[row][column] > counts[best][column]) {
                    best = row;
                }
            }
            dominant.add(segments.isEmpty() ? "" : segments.get(best));
        }
        ClusterAgreement.Measures measures = ClusterAgreement.measure(counts);
        return new SegmentComparison(segments, clusters, counts, dominant, measures.customers(),
                measures.agreeing(), measures.disagreeing(), round(measures.agreement()),
                round(measures.reverseAgreement()), round(measures.adjustedRand()),
                round(measures.normalizedMutualInfo()), runs.findSilhouette(runId).orElse(null));
    }

    /** The two newest successful runs side by side, for example before and after a new load of orders. */
    public RunChanges changes() {
        List<SegmentationRun> newest = runs.findLatestSuccessful(2);
        if (newest.isEmpty()) {
            return new RunChanges(null, null, List.of(), List.of());
        }
        SegmentationRun latest = newest.get(0);
        SegmentationRun previous = newest.size() > 1 ? newest.get(1) : null;

        Map<String, SegmentHistoryRow> before = segmentRows(previous);
        Map<String, SegmentHistoryRow> after = segmentRows(latest);
        List<SegmentChange> segments = new ArrayList<>();
        for (String name : RfmSegments.segmentNames()) {
            SegmentHistoryRow oldRow = before.get(name);
            SegmentHistoryRow newRow = after.get(name);
            if (oldRow != null || newRow != null) {
                segments.add(new SegmentChange(name, customersOf(oldRow), customersOf(newRow),
                        revenueOf(oldRow), revenueOf(newRow)));
            }
        }

        Map<String, ClusterProfile> oldClusters = clustersByLabel(previous);
        Map<String, ClusterProfile> newClusters = clustersByLabel(latest);
        TreeSet<String> labels = new TreeSet<>(oldClusters.keySet());
        labels.addAll(newClusters.keySet());
        List<ClusterChange> clusters = new ArrayList<>();
        for (String label : labels) {
            ClusterProfile oldCluster = oldClusters.get(label);
            ClusterProfile newCluster = newClusters.get(label);
            clusters.add(new ClusterChange(label,
                    oldCluster == null ? 0 : oldCluster.customers(),
                    newCluster == null ? 0 : newCluster.customers(),
                    oldCluster == null ? 0 : oldCluster.averageMonetary(),
                    newCluster == null ? 0 : newCluster.averageMonetary()));
        }
        return new RunChanges(previous == null ? null : summary(previous), summary(latest), segments, clusters);
    }

    public ClusterOverview clusters() {
        Optional<SegmentationRun> latest = runs.findLatestSuccessful();
        if (latest.isEmpty()) {
            return new ClusterOverview(List.of(), List.of(), null);
        }
        long runId = latest.get().id();
        List<ClusterProfile> profiles = runs.findClusters(runId);
        long total = profiles.stream().mapToLong(ClusterProfile::customers).sum();
        List<ClusterView> views = profiles.stream()
                .map(profile -> new ClusterView(
                        profile.clusterId(),
                        profile.label(),
                        profile.customers(),
                        share(profile.customers(), total),
                        profile.averageRecencyDays(),
                        profile.averageFrequency(),
                        profile.averageMonetary()))
                .toList();
        return new ClusterOverview(views, runs.findElbow(runId), latest.get().chosenK());
    }

    public PageResult<CustomerRow> customers(CustomerQuery query) {
        Optional<SegmentationRun> latest = runs.findLatestSuccessful();
        if (latest.isEmpty()) {
            return new PageResult<>(List.of(), 0, query.page(), query.size());
        }
        return customers.findCustomers(latest.get().id(), query);
    }

    private RunSummary summary(SegmentationRun run) {
        return new RunSummary(run.id(), run.finishedAt(), run.etlRunId(), run.asOfDate(),
                run.customersScored() == null ? 0 : run.customersScored(), run.chosenK(),
                runs.findSilhouette(run.id()).orElse(null));
    }

    private Map<String, SegmentHistoryRow> segmentRows(SegmentationRun run) {
        Map<String, SegmentHistoryRow> rows = new LinkedHashMap<>();
        if (run != null) {
            customers.findSegmentHistory(run.id()).forEach(row -> rows.put(row.segment(), row));
        }
        return rows;
    }

    private Map<String, ClusterProfile> clustersByLabel(SegmentationRun run) {
        Map<String, ClusterProfile> byLabel = new LinkedHashMap<>();
        if (run != null) {
            runs.findClusters(run.id()).forEach(profile -> byLabel.put(profile.label(), profile));
        }
        return byLabel;
    }

    private static long customersOf(SegmentHistoryRow row) {
        return row == null ? 0 : row.customers();
    }

    private static double revenueOf(SegmentHistoryRow row) {
        return row == null ? 0 : row.totalRevenue();
    }

    private static int indexOfCluster(List<SegmentComparison.ClusterRef> clusters, int clusterId) {
        for (int i = 0; i < clusters.size(); i++) {
            if (clusters.get(i).clusterId() == clusterId) {
                return i;
            }
        }
        return -1;
    }

    private static double round(double value) {
        return Math.round(value * 10000) / 10000.0;
    }

    private boolean hasSuccessfulRun() {
        return runs.findLatestSuccessful().isPresent();
    }

    /** The part of the total as a fraction with four decimals. */
    private static double share(long part, long total) {
        if (total == 0) {
            return 0;
        }
        return Math.round((double) part * 10000 / total) / 10000.0;
    }
}
