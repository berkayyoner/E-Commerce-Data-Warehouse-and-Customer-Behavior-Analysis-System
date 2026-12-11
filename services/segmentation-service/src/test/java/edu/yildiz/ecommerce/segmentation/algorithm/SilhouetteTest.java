package edu.yildiz.ecommerce.segmentation.algorithm;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SilhouetteTest {

    private static final double[][] TWO_BLOBS = {
            {0.0, 0.0}, {0.1, 0.0}, {0.0, 0.1}, {0.1, 0.1},
            {10.0, 10.0}, {10.1, 10.0}, {10.0, 10.1}, {10.1, 10.1}};

    @Test
    void wellSeparatedClustersScoreNearOne() {
        int[] assignments = {0, 0, 0, 0, 1, 1, 1, 1};

        assertThat(Silhouette.score(TWO_BLOBS, assignments, 2)).isGreaterThan(0.95);
    }

    @Test
    void aWrongAssignmentScoresBelowTheRightOne() {
        int[] right = {0, 0, 0, 0, 1, 1, 1, 1};
        int[] mixed = {0, 1, 0, 1, 0, 1, 0, 1};

        assertThat(Silhouette.score(TWO_BLOBS, mixed, 2)).isLessThan(Silhouette.score(TWO_BLOBS, right, 2));
    }

    @Test
    void oneClusterHasNoSilhouette() {
        assertThat(Silhouette.score(TWO_BLOBS, new int[8], 1)).isZero();
    }

    @Test
    void aSampleGivesTheSameScoreEveryTime() {
        int[] assignments = {0, 0, 0, 0, 1, 1, 1, 1};

        double first = Silhouette.score(TWO_BLOBS, assignments, 2, 5, 7L);
        double second = Silhouette.score(TWO_BLOBS, assignments, 2, 5, 7L);

        assertThat(first).isEqualTo(second);
    }
}
