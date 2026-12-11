package edu.yildiz.ecommerce.segmentation.model;

/** The size and the average spending of a cluster label in the previous run and in the latest run. */
public record ClusterChange(String label, long previousCustomers, long currentCustomers,
                            double previousAverageMonetary, double currentAverageMonetary) {
}
