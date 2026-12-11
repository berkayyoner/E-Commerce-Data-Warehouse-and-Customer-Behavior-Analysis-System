package edu.yildiz.ecommerce.segmentation.model;

/** The number of customers that are in one RFM segment and in one K-Means cluster. */
public record SegmentClusterCount(String segment, int clusterId, long customers) {
}
