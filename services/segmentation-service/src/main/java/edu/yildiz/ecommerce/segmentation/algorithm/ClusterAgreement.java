package edu.yildiz.ecommerce.segmentation.algorithm;

/**
 * Measures how much two groupings of the same customers agree. The input is a contingency table: rows are the
 * groups of the first method (the RFM segments), columns the groups of the second (the K-Means clusters), and a cell
 * counts the customers that are in both.
 */
public final class ClusterAgreement {

    /**
     * @param customers            all customers in the table
     * @param agreeing             customers who sit in the dominant segment of their cluster
     * @param agreement            agreeing divided by customers (a purity of the clusters against the segments)
     * @param reverseAgreement     the same with the roles swapped: customers in the dominant cluster of their segment
     * @param adjustedRand         the adjusted Rand index: 1 for identical groupings, about 0 for unrelated ones
     * @param normalizedMutualInfo shared information of the two groupings from 0 (unrelated) to 1 (identical)
     */
    public record Measures(long customers, long agreeing, double agreement, double reverseAgreement,
                           double adjustedRand, double normalizedMutualInfo) {

        public long disagreeing() {
            return customers - agreeing;
        }
    }

    private ClusterAgreement() {
    }

    public static Measures measure(long[][] table) {
        int rows = table.length;
        int columns = rows == 0 ? 0 : table[0].length;
        long[] rowTotals = new long[rows];
        long[] columnTotals = new long[columns];
        long customers = 0;
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                rowTotals[row] += table[row][column];
                columnTotals[column] += table[row][column];
                customers += table[row][column];
            }
        }
        if (customers == 0) {
            return new Measures(0, 0, 0, 0, 0, 0);
        }
        long agreeing = 0;
        for (int column = 0; column < columns; column++) {
            long largest = 0;
            for (int row = 0; row < rows; row++) {
                largest = Math.max(largest, table[row][column]);
            }
            agreeing += largest;
        }
        long reverseAgreeing = 0;
        for (int row = 0; row < rows; row++) {
            long largest = 0;
            for (int column = 0; column < columns; column++) {
                largest = Math.max(largest, table[row][column]);
            }
            reverseAgreeing += largest;
        }
        return new Measures(customers, agreeing, (double) agreeing / customers,
                (double) reverseAgreeing / customers, adjustedRand(table, rowTotals, columnTotals, customers),
                normalizedMutualInformation(table, rowTotals, columnTotals, customers));
    }

    private static double adjustedRand(long[][] table, long[] rowTotals, long[] columnTotals, long customers) {
        double together = 0;
        for (long[] row : table) {
            for (long cell : row) {
                together += pairs(cell);
            }
        }
        double rowPairs = 0;
        for (long total : rowTotals) {
            rowPairs += pairs(total);
        }
        double columnPairs = 0;
        for (long total : columnTotals) {
            columnPairs += pairs(total);
        }
        double expected = rowPairs * columnPairs / pairs(customers);
        double maximum = (rowPairs + columnPairs) / 2;
        if (maximum == expected) {
            return 1;
        }
        return (together - expected) / (maximum - expected);
    }

    private static double normalizedMutualInformation(long[][] table, long[] rowTotals, long[] columnTotals,
                                                      long customers) {
        double mutual = 0;
        for (int row = 0; row < table.length; row++) {
            for (int column = 0; column < columnTotals.length; column++) {
                long cell = table[row][column];
                if (cell > 0) {
                    double joint = (double) cell / customers;
                    mutual += joint * Math.log(joint * customers * customers
                            / ((double) rowTotals[row] * columnTotals[column]));
                }
            }
        }
        double entropies = entropy(rowTotals, customers) + entropy(columnTotals, customers);
        return entropies == 0 ? 1 : 2 * mutual / entropies;
    }

    private static double entropy(long[] totals, long customers) {
        double entropy = 0;
        for (long total : totals) {
            if (total > 0) {
                double share = (double) total / customers;
                entropy -= share * Math.log(share);
            }
        }
        return entropy;
    }

    private static double pairs(long count) {
        return count * (count - 1) / 2.0;
    }
}
