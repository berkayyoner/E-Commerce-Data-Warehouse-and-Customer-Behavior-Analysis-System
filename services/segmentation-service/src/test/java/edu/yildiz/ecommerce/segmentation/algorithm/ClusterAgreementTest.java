package edu.yildiz.ecommerce.segmentation.algorithm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class ClusterAgreementTest {

    @Test
    void identicalGroupingsAgreeCompletely() {
        long[][] table = {{50, 0, 0}, {0, 30, 0}, {0, 0, 20}};

        ClusterAgreement.Measures measures = ClusterAgreement.measure(table);

        assertThat(measures.customers()).isEqualTo(100);
        assertThat(measures.agreement()).isEqualTo(1.0);
        assertThat(measures.adjustedRand()).isCloseTo(1.0, within(1e-9));
        assertThat(measures.normalizedMutualInfo()).isCloseTo(1.0, within(1e-9));
        assertThat(measures.disagreeing()).isZero();
    }

    @Test
    void groupsThatDoNotDependOnEachOtherAgreeAboutAsMuchAsChance() {
        long[][] table = {{25, 25}, {25, 25}};

        ClusterAgreement.Measures measures = ClusterAgreement.measure(table);

        assertThat(measures.adjustedRand()).isCloseTo(0.0, within(0.02));
        assertThat(measures.normalizedMutualInfo()).isCloseTo(0.0, within(1e-9));
        assertThat(measures.agreement()).isEqualTo(0.5);
    }

    @Test
    void theDisagreeingCustomersAreThoseOutsideTheDominantSegmentOfTheirCluster() {
        // Cluster 0 is mostly segment A (80 of 100), cluster 1 mostly segment B (70 of 100).
        long[][] table = {{80, 30}, {20, 70}};

        ClusterAgreement.Measures measures = ClusterAgreement.measure(table);

        assertThat(measures.agreeing()).isEqualTo(150);
        assertThat(measures.disagreeing()).isEqualTo(50);
        assertThat(measures.agreement()).isEqualTo(0.75);
    }

    @Test
    void mergedClustersLowerTheReverseAgreement() {
        // One K-Means cluster holds two whole segments, so the clusters are pure but the segments are split.
        long[][] table = {{40, 0}, {40, 0}, {0, 20}};

        ClusterAgreement.Measures measures = ClusterAgreement.measure(table);

        assertThat(measures.agreement()).isEqualTo(0.6);
        assertThat(measures.reverseAgreement()).isEqualTo(1.0);
    }

    @Test
    void anEmptyTableMeasuresNothing() {
        assertThat(ClusterAgreement.measure(new long[0][0]).customers()).isZero();
    }
}
