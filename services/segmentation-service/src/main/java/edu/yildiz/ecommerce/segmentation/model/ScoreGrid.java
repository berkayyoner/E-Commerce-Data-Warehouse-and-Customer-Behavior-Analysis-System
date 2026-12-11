package edu.yildiz.ecommerce.segmentation.model;

import java.util.List;

/**
 * A heat map over two of the three RFM scores. Every customer sits in exactly one cell of every map, so the cells of
 * each map add up to the same customer count and the same revenue; the page shows these totals as a check.
 *
 * @param rows    the score on the rows: RECENCY, FREQUENCY or MONETARY
 * @param columns the score on the columns
 */
public record ScoreGrid(ScoreDimension rows, ScoreDimension columns, long totalCustomers, double totalRevenue,
                        List<ScoreGridCell> cells) {
}
