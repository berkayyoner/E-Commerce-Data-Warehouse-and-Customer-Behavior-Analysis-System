package edu.yildiz.ecommerce.segmentation.model;

/** The size and the revenue of an RFM segment in the previous run and in the latest run. */
public record SegmentChange(String segment, long previousCustomers, long currentCustomers,
                            double previousRevenue, double currentRevenue) {
}
