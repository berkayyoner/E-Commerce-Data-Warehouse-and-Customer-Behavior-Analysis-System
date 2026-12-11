package edu.yildiz.ecommerce.segmentation.model;

import java.util.List;

/**
 * The rule based RFM segments against the K-Means clusters of the latest run.
 *
 * @param segments        the segment of every row of the table
 * @param clusters        the cluster of every column of the table
 * @param counts          counts[row][column] customers are in that segment and in that cluster
 * @param dominantSegment for every cluster, the segment most of its customers belong to
 * @param silhouette      the K-Means silhouette score on a sample, null when it was not measured
 */
public record SegmentComparison(
        List<String> segments,
        List<ClusterRef> clusters,
        long[][] counts,
        List<String> dominantSegment,
        long customers,
        long agreeing,
        long disagreeing,
        double agreement,
        double reverseAgreement,
        double adjustedRand,
        double normalizedMutualInfo,
        Double silhouette) {

    /** A cluster as a column of the table. */
    public record ClusterRef(int clusterId, String label) {
    }
}
