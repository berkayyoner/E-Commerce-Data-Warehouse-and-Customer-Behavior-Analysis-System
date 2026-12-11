package edu.yildiz.ecommerce.segmentation.model;

import java.util.List;

/**
 * What changed between the two newest successful runs, for example before and after a new TPC-C load. The previous
 * run is null when only one run has succeeded.
 */
public record RunChanges(RunSummary previous, RunSummary latest, List<SegmentChange> segments,
                         List<ClusterChange> clusters) {
}
