package edu.yildiz.ecommerce.segmentation.model;

/** An RFM segment as it was stored when a run finished. */
public record SegmentHistoryRow(String segment, long customers, double averageMonetary, double totalRevenue) {
}
