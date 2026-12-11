package edu.yildiz.ecommerce.segmentation.rfm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

class RfmSegmentsTest {

    @Test
    void everyScoreCombinationMapsToExactlyOneKnownSegment() {
        List<String> names = RfmSegments.segmentNames();

        for (int recency = 1; recency <= 5; recency++) {
            for (int frequency = 1; frequency <= 5; frequency++) {
                for (int monetary = 1; monetary <= 5; monetary++) {
                    assertThat(names).contains(RfmSegments.classify(recency, frequency, monetary));
                }
            }
        }
    }

    @Test
    void theSegmentNamesAreNineDistinctNames() {
        assertThat(RfmSegments.segmentNames()).hasSize(9).doesNotHaveDuplicates();
    }

    @Test
    void championsBuyOftenRecentlyAndSpendMuch() {
        assertThat(RfmSegments.classify(5, 5, 5)).isEqualTo("Champions");
        assertThat(RfmSegments.classify(4, 4, 4)).isEqualTo("Champions");
    }

    @Test
    void theSameRecencyAndFrequencyChangeSegmentWhenTheMonetaryScoreChanges() {
        assertThat(RfmSegments.classify(5, 5, 5)).isEqualTo("Champions");
        assertThat(RfmSegments.classify(5, 5, 3)).isEqualTo("Loyal Customers");
        assertThat(RfmSegments.classify(5, 5, 2)).isEqualTo("Promising");
    }

    @Test
    void recentCustomersWithFewOrdersButHighSpendingAreBigSpenders() {
        assertThat(RfmSegments.classify(4, 2, 5)).isEqualTo("Big Spenders");
        assertThat(RfmSegments.classify(4, 2, 2)).isEqualTo("Promising");
    }

    @Test
    void customersWithOneRecentOrderAreNewCustomers() {
        assertThat(RfmSegments.classify(5, 1, 2)).isEqualTo("New Customers");
    }

    @Test
    void frequentHighSpendersWhoStoppedBuyingCannotBeLost() {
        assertThat(RfmSegments.classify(1, 5, 5)).isEqualTo("Cannot Lose Them");
        assertThat(RfmSegments.classify(2, 4, 4)).isEqualTo("Cannot Lose Them");
    }

    @Test
    void frequentButLessValuableCustomersWhoStoppedBuyingAreAtRisk() {
        assertThat(RfmSegments.classify(2, 4, 3)).isEqualTo("At Risk");
        assertThat(RfmSegments.classify(1, 5, 2)).isEqualTo("At Risk");
    }

    @Test
    void customersWhoOnlyBoughtLongAgoAreLost() {
        assertThat(RfmSegments.classify(1, 1, 1)).isEqualTo("Lost");
    }

    @Test
    void middleScoresAreLoyalOrPromising() {
        assertThat(RfmSegments.classify(3, 3, 3)).isEqualTo("Loyal Customers");
        assertThat(RfmSegments.classify(3, 1, 1)).isEqualTo("Promising");
    }

    @Test
    void unmatchedCombinationsFallBackToHibernating() {
        assertThat(RfmSegments.classify(2, 2, 2)).isEqualTo("Hibernating");
    }

    @Test
    void scoresOutsideOneToFiveAreRejected() {
        assertThatThrownBy(() -> RfmSegments.classify(0, 3, 3)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RfmSegments.classify(3, 6, 3)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RfmSegments.classify(3, 3, 9)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theSqlCaseExpressionCarriesTheSameRules() {
        String sql = RfmSegments.caseExpression("r_score", "f_score", "m_score");

        assertThat(sql).startsWith("CASE WHEN r_score BETWEEN 4 AND 5 AND f_score BETWEEN 4 AND 5"
                + " AND m_score BETWEEN 4 AND 5 THEN 'Champions'");
        assertThat(sql).contains("THEN 'Big Spenders'", "THEN 'Cannot Lose Them'", "THEN 'At Risk'",
                "THEN 'New Customers'", "THEN 'Lost'", "THEN 'Promising'");
        assertThat(sql).endsWith("ELSE 'Hibernating' END");
    }

    @Test
    void theSqlRulesAndTheJavaRulesAgreeOnEveryCombination() {
        // The SQL text is evaluated by a tiny interpreter of the generated BETWEEN conditions.
        String sql = RfmSegments.caseExpression("r", "f", "m");
        for (int r = 1; r <= 5; r++) {
            for (int f = 1; f <= 5; f++) {
                for (int m = 1; m <= 5; m++) {
                    assertThat(evaluate(sql, r, f, m)).isEqualTo(RfmSegments.classify(r, f, m));
                }
            }
        }
    }

    private static String evaluate(String caseSql, int r, int f, int m) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(
                "WHEN r BETWEEN (\\d) AND (\\d) AND f BETWEEN (\\d) AND (\\d) AND m BETWEEN (\\d) AND (\\d) THEN '([^']+)'")
                .matcher(caseSql);
        while (matcher.find()) {
            boolean match = r >= Integer.parseInt(matcher.group(1)) && r <= Integer.parseInt(matcher.group(2))
                    && f >= Integer.parseInt(matcher.group(3)) && f <= Integer.parseInt(matcher.group(4))
                    && m >= Integer.parseInt(matcher.group(5)) && m <= Integer.parseInt(matcher.group(6));
            if (match) {
                return matcher.group(7);
            }
        }
        return RfmSegments.FALLBACK;
    }
}
