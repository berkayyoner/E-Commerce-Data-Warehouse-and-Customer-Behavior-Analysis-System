package edu.yildiz.ecommerce.segmentation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import edu.yildiz.ecommerce.segmentation.model.ClusterOverview;
import edu.yildiz.ecommerce.segmentation.model.ClusterProfile;
import edu.yildiz.ecommerce.segmentation.model.ClusterView;
import edu.yildiz.ecommerce.segmentation.model.CustomerQuery;
import edu.yildiz.ecommerce.segmentation.model.CustomerRow;
import edu.yildiz.ecommerce.segmentation.model.ElbowPoint;
import edu.yildiz.ecommerce.segmentation.model.PageResult;
import edu.yildiz.ecommerce.segmentation.model.RunChanges;
import edu.yildiz.ecommerce.segmentation.model.RunStatus;
import edu.yildiz.ecommerce.segmentation.model.ScoreDimension;
import edu.yildiz.ecommerce.segmentation.model.ScoreGrid;
import edu.yildiz.ecommerce.segmentation.model.SegmentClusterCount;
import edu.yildiz.ecommerce.segmentation.model.SegmentComparison;
import edu.yildiz.ecommerce.segmentation.model.SegmentHistoryRow;
import edu.yildiz.ecommerce.segmentation.model.SegmentationRun;
import edu.yildiz.ecommerce.segmentation.repository.CustomerSegmentRepository;
import edu.yildiz.ecommerce.segmentation.repository.SegmentationRunRepository;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SegmentationReadServiceTest {

    private final SegmentationRunRepository runs = mock(SegmentationRunRepository.class);
    private final CustomerSegmentRepository customers = mock(CustomerSegmentRepository.class);
    private final SegmentationReadService service = new SegmentationReadService(runs, customers);

    private static SegmentationRun successfulRun(long id, int chosenK) {
        return new SegmentationRun(id, RunStatus.SUCCESS, Instant.parse("2026-11-23T10:00:00Z"),
                Instant.parse("2026-11-23T10:05:00Z"), 4L, LocalDate.of(2026, 11, 23), 1000L, chosenK, null);
    }

    @Test
    void segmentsAreEmptyWithoutASuccessfulRun() {
        when(runs.findLatestSuccessful()).thenReturn(Optional.empty());

        assertThat(service.segments()).isEmpty();
        assertThat(service.rfmGrid(ScoreDimension.RECENCY, ScoreDimension.FREQUENCY).cells()).isEmpty();
        assertThat(service.comparison().customers()).isZero();
        verify(customers, never()).findSegments();
    }

    @Test
    void clustersCarryTheirShareAndTheChosenK() {
        when(runs.findLatestSuccessful()).thenReturn(Optional.of(successfulRun(12, 3)));
        when(runs.findClusters(12L)).thenReturn(List.of(
                new ClusterProfile(0, "Active high value", 600, 5, 8, 400),
                new ClusterProfile(1, "Dormant low value", 300, 60, 2, 50),
                new ClusterProfile(2, "Lapsed high value", 100, 70, 9, 300)));
        when(runs.findElbow(12L)).thenReturn(List.of(new ElbowPoint(2, 900), new ElbowPoint(3, 400)));

        ClusterOverview overview = service.clusters();

        assertThat(overview.chosenK()).isEqualTo(3);
        assertThat(overview.clusters()).extracting(ClusterView::share).containsExactly(0.6, 0.3, 0.1);
        assertThat(overview.elbow()).hasSize(2);
    }

    @Test
    void clustersAreEmptyWithoutASuccessfulRun() {
        when(runs.findLatestSuccessful()).thenReturn(Optional.empty());

        ClusterOverview overview = service.clusters();

        assertThat(overview.clusters()).isEmpty();
        assertThat(overview.elbow()).isEmpty();
        assertThat(overview.chosenK()).isNull();
    }

    @Test
    void customersAnswerAnEmptyPageWithoutASuccessfulRun() {
        when(runs.findLatestSuccessful()).thenReturn(Optional.empty());
        CustomerQuery query = CustomerQuery.of(null, null, null, null, null, 2, 10);

        PageResult<CustomerRow> page = service.customers(query);

        assertThat(page.content()).isEmpty();
        assertThat(page.total()).isZero();
        assertThat(page.page()).isEqualTo(2);
        assertThat(page.size()).isEqualTo(10);
        verify(customers, never()).findCustomers(anyLong(), any());
    }

    @Test
    void customersAreReadForTheLatestSuccessfulRun() {
        CustomerQuery query = CustomerQuery.of(null, null, null, null, null, 0, 20);
        PageResult<CustomerRow> expected = new PageResult<>(List.of(), 0, 0, 20);
        when(runs.findLatestSuccessful()).thenReturn(Optional.of(successfulRun(12, 4)));
        when(customers.findCustomers(12L, query)).thenReturn(expected);

        assertThat(service.customers(query)).isSameAs(expected);
    }

    @Test
    void theHeatMapNeedsTwoDifferentScores() {
        assertThatThrownBy(() -> service.rfmGrid(ScoreDimension.MONETARY, ScoreDimension.MONETARY))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theHeatMapIsReadForTheRequestedScores() {
        ScoreGrid grid = new ScoreGrid(ScoreDimension.RECENCY, ScoreDimension.MONETARY, 0, 0, List.of());
        when(runs.findLatestSuccessful()).thenReturn(Optional.of(successfulRun(12, 4)));
        when(customers.findScoreGrid(ScoreDimension.RECENCY, ScoreDimension.MONETARY)).thenReturn(grid);

        assertThat(service.rfmGrid(ScoreDimension.RECENCY, ScoreDimension.MONETARY)).isSameAs(grid);
    }

    @Test
    void theComparisonCountsCustomersPerSegmentAndClusterAndNamesTheDominantSegment() {
        when(runs.findLatestSuccessful()).thenReturn(Optional.of(successfulRun(12, 2)));
        when(runs.findClusters(12L)).thenReturn(List.of(
                new ClusterProfile(0, "Active high value", 100, 5, 8, 400),
                new ClusterProfile(1, "Dormant low value", 100, 60, 2, 50)));
        when(runs.findSilhouette(12L)).thenReturn(Optional.of(0.41));
        when(customers.findSegmentClusterCounts()).thenReturn(List.of(
                new SegmentClusterCount("Champions", 0, 80),
                new SegmentClusterCount("Loyal Customers", 0, 20),
                new SegmentClusterCount("Lost", 1, 70),
                new SegmentClusterCount("Champions", 1, 30)));

        SegmentComparison comparison = service.comparison();

        assertThat(comparison.segments()).containsExactly("Champions", "Loyal Customers", "Lost");
        assertThat(comparison.counts()).isDeepEqualTo(new long[][] {{80, 30}, {20, 0}, {0, 70}});
        assertThat(comparison.dominantSegment()).containsExactly("Champions", "Lost");
        assertThat(comparison.customers()).isEqualTo(200);
        assertThat(comparison.agreeing()).isEqualTo(150);
        assertThat(comparison.disagreeing()).isEqualTo(50);
        assertThat(comparison.agreement()).isEqualTo(0.75);
        assertThat(comparison.silhouette()).isEqualTo(0.41);
    }

    @Test
    void theChangesPutTheTwoNewestRunsSideBySide() {
        when(runs.findLatestSuccessful(2)).thenReturn(List.of(successfulRun(12, 3), successfulRun(9, 3)));
        when(customers.findSegmentHistory(9L)).thenReturn(List.of(
                new SegmentHistoryRow("Champions", 100, 500, 50_000),
                new SegmentHistoryRow("Lost", 300, 40, 12_000)));
        when(customers.findSegmentHistory(12L)).thenReturn(List.of(
                new SegmentHistoryRow("Champions", 130, 520, 67_600),
                new SegmentHistoryRow("Lost", 250, 40, 10_000)));
        when(runs.findClusters(9L)).thenReturn(List.of(new ClusterProfile(0, "Active high value", 100, 5, 8, 400)));
        when(runs.findClusters(12L)).thenReturn(List.of(
                new ClusterProfile(0, "Active high value", 140, 4, 9, 420),
                new ClusterProfile(1, "Recent low spenders", 20, 3, 1, 30)));

        RunChanges changes = service.changes();

        assertThat(changes.previous().runId()).isEqualTo(9L);
        assertThat(changes.latest().runId()).isEqualTo(12L);
        assertThat(changes.segments()).extracting("segment", "previousCustomers", "currentCustomers")
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("Champions", 100L, 130L),
                        org.assertj.core.groups.Tuple.tuple("Lost", 300L, 250L));
        assertThat(changes.clusters()).extracting("label", "previousCustomers", "currentCustomers")
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("Active high value", 100L, 140L),
                        org.assertj.core.groups.Tuple.tuple("Recent low spenders", 0L, 20L));
    }

    @Test
    void theChangesHaveNoPreviousRunAfterTheFirstRun() {
        when(runs.findLatestSuccessful(2)).thenReturn(List.of(successfulRun(12, 3)));
        when(customers.findSegmentHistory(12L)).thenReturn(List.of(new SegmentHistoryRow("Lost", 10, 1, 10)));
        when(runs.findClusters(12L)).thenReturn(List.of());

        RunChanges changes = service.changes();

        assertThat(changes.previous()).isNull();
        assertThat(changes.segments()).hasSize(1);
        assertThat(changes.segments().get(0).previousCustomers()).isZero();
    }
}
