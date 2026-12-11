package edu.yildiz.ecommerce.segmentation.model;

import java.time.Instant;
import java.time.LocalDate;

/** A segmentation run as it appears in the comparison of two runs. */
public record RunSummary(long runId, Instant finishedAt, long etlRunId, LocalDate asOfDate, long customers,
                         Integer chosenK, Double silhouette) {
}
