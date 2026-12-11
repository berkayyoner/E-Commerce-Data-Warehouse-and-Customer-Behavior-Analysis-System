package edu.yildiz.ecommerce.segmentation.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import edu.yildiz.ecommerce.segmentation.model.ClusterOverview;
import edu.yildiz.ecommerce.segmentation.model.ClusterView;
import edu.yildiz.ecommerce.segmentation.model.CustomerQuery;
import edu.yildiz.ecommerce.segmentation.model.CustomerRow;
import edu.yildiz.ecommerce.segmentation.model.CustomerSort;
import edu.yildiz.ecommerce.segmentation.model.ElbowPoint;
import edu.yildiz.ecommerce.segmentation.model.PageResult;
import edu.yildiz.ecommerce.segmentation.model.RunChanges;
import edu.yildiz.ecommerce.segmentation.model.ScoreDimension;
import edu.yildiz.ecommerce.segmentation.model.ScoreGrid;
import edu.yildiz.ecommerce.segmentation.model.ScoreGridCell;
import edu.yildiz.ecommerce.segmentation.model.SegmentComparison;
import edu.yildiz.ecommerce.segmentation.model.SegmentSummary;
import edu.yildiz.ecommerce.segmentation.service.SegmentationReadService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class SegmentationControllerTest {

    private final SegmentationReadService service = mock(SegmentationReadService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new SegmentationController(service))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    private static CustomerRow customer() {
        return new CustomerRow("1-2-3", "Ada Lovelace", "North", 4, 9, 812.5, 5, 5, 5, "Champions", 0,
                "Active high value");
    }

    @Test
    void segmentsAnswerTheSegmentSummaries() throws Exception {
        when(service.segments()).thenReturn(List.of(
                new SegmentSummary("Champions", 4200, 0.1234, 5.5, 12.0, 640.25, 2_688_000.5)));

        mvc.perform(get("/api/segmentation/segments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].segment").value("Champions"))
                .andExpect(jsonPath("$[0].share").value(0.1234))
                .andExpect(jsonPath("$[0].totalRevenue").value(2_688_000.5));
    }

    @Test
    void rfmGridAnswersTheCellsOfRecencyByFrequencyByDefault() throws Exception {
        when(service.rfmGrid(ScoreDimension.RECENCY, ScoreDimension.FREQUENCY)).thenReturn(new ScoreGrid(
                ScoreDimension.RECENCY, ScoreDimension.FREQUENCY, 310, 141_050.0,
                List.of(new ScoreGridCell(5, 4, 310, 455.0, 141_050.0))));

        mvc.perform(get("/api/segmentation/rfm-grid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows").value("RECENCY"))
                .andExpect(jsonPath("$.columns").value("FREQUENCY"))
                .andExpect(jsonPath("$.totalCustomers").value(310))
                .andExpect(jsonPath("$.cells[0].rowScore").value(5))
                .andExpect(jsonPath("$.cells[0].columnScore").value(4))
                .andExpect(jsonPath("$.cells[0].customers").value(310));
    }

    @Test
    void rfmGridTakesTheScoresFromTheRequest() throws Exception {
        when(service.rfmGrid(ScoreDimension.FREQUENCY, ScoreDimension.MONETARY)).thenReturn(new ScoreGrid(
                ScoreDimension.FREQUENCY, ScoreDimension.MONETARY, 0, 0, List.of()));

        mvc.perform(get("/api/segmentation/rfm-grid").param("rows", "F").param("columns", "monetary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows").value("FREQUENCY"))
                .andExpect(jsonPath("$.columns").value("MONETARY"));
    }

    @Test
    void rfmGridRefusesAnUnknownScore() throws Exception {
        mvc.perform(get("/api/segmentation/rfm-grid").param("rows", "price"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void comparisonAnswersTheTableAndTheMeasures() throws Exception {
        when(service.comparison()).thenReturn(new SegmentComparison(
                List.of("Champions", "Lost"),
                List.of(new SegmentComparison.ClusterRef(0, "Active high value")),
                new long[][] {{80}, {20}}, List.of("Champions"), 100, 80, 20, 0.8, 0.8, 0.5, 0.4, 0.33));

        mvc.perform(get("/api/segmentation/comparison"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.segments[0]").value("Champions"))
                .andExpect(jsonPath("$.counts[0][0]").value(80))
                .andExpect(jsonPath("$.disagreeing").value(20))
                .andExpect(jsonPath("$.adjustedRand").value(0.5))
                .andExpect(jsonPath("$.silhouette").value(0.33));
    }

    @Test
    void changesAnswerTheTwoRunsAndTheirDifferences() throws Exception {
        when(service.changes()).thenReturn(new RunChanges(null, null, List.of(), List.of()));

        mvc.perform(get("/api/segmentation/changes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.segments").isArray());
    }

    @Test
    void clustersAnswerTheLabelsTheElbowAndTheChosenK() throws Exception {
        when(service.clusters()).thenReturn(new ClusterOverview(
                List.of(new ClusterView(0, "Active high value", 600, 0.6, 5, 8, 400)),
                List.of(new ElbowPoint(2, 900), new ElbowPoint(3, 400)),
                3));

        mvc.perform(get("/api/segmentation/clusters"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clusters[0].label").value("Active high value"))
                .andExpect(jsonPath("$.clusters[0].share").value(0.6))
                .andExpect(jsonPath("$.elbow[0].k").value(2))
                .andExpect(jsonPath("$.chosenK").value(3));
    }

    @Test
    void customersAnswerAPageOfRows() throws Exception {
        when(service.customers(any())).thenReturn(new PageResult<>(List.of(customer()), 1, 0, 20));

        mvc.perform(get("/api/segmentation/customers").param("segment", "Champions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.content[0].customerId").value("1-2-3"))
                .andExpect(jsonPath("$.content[0].clusterLabel").value("Active high value"));
    }

    @Test
    void customersPassTheParametersAsAValidatedQuery() throws Exception {
        when(service.customers(any())).thenReturn(new PageResult<>(List.of(), 0, 2, 50));

        mvc.perform(get("/api/segmentation/customers")
                        .param("cluster", "1")
                        .param("search", "ada")
                        .param("sort", "recencyDays")
                        .param("direction", "asc")
                        .param("page", "2")
                        .param("size", "50"))
                .andExpect(status().isOk());

        ArgumentCaptor<CustomerQuery> captor = ArgumentCaptor.forClass(CustomerQuery.class);
        verify(service).customers(captor.capture());
        CustomerQuery query = captor.getValue();
        assertThat(query.cluster()).isEqualTo(1);
        assertThat(query.search()).isEqualTo("ada");
        assertThat(query.sort()).isEqualTo(CustomerSort.RECENCY_DAYS);
        assertThat(query.descending()).isFalse();
        assertThat(query.page()).isEqualTo(2);
        assertThat(query.size()).isEqualTo(50);
    }

    @Test
    void customersDefaultToMonetaryDescending() throws Exception {
        when(service.customers(any())).thenReturn(new PageResult<>(List.of(), 0, 0, 20));

        mvc.perform(get("/api/segmentation/customers")).andExpect(status().isOk());

        ArgumentCaptor<CustomerQuery> captor = ArgumentCaptor.forClass(CustomerQuery.class);
        verify(service).customers(captor.capture());
        assertThat(captor.getValue().sort()).isEqualTo(CustomerSort.MONETARY);
        assertThat(captor.getValue().descending()).isTrue();
    }

    @Test
    void customersRejectAnUnknownSortColumn() throws Exception {
        mvc.perform(get("/api/segmentation/customers").param("sort", "password"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void customersRejectAnUnknownSegment() throws Exception {
        mvc.perform(get("/api/segmentation/customers").param("segment", "Stars"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void customersRejectANonNumericCluster() throws Exception {
        mvc.perform(get("/api/segmentation/customers").param("cluster", "one"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void customersRejectASizeAboveOneHundred() throws Exception {
        mvc.perform(get("/api/segmentation/customers").param("size", "250"))
                .andExpect(status().isBadRequest());
    }
}
