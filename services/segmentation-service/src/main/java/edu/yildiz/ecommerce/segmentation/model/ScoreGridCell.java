package edu.yildiz.ecommerce.segmentation.model;

/**
 * One cell of an RFM heat map: the customers whose row score and column score are these, and what they spent.
 * Only combinations that have customers are returned.
 */
public record ScoreGridCell(int rowScore, int columnScore, long customers, double averageMonetary,
                            double totalRevenue) {
}
