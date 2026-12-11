package edu.yildiz.ecommerce.segmentation.model;

/** One of the three RFM scores, with the column of the segment table that holds it. */
public enum ScoreDimension {

    RECENCY("r_score"),
    FREQUENCY("f_score"),
    MONETARY("m_score");

    private final String column;

    ScoreDimension(String column) {
        this.column = column;
    }

    public String column() {
        return column;
    }

    /** Accepts the full name or the letter, in any case: recency, R, frequency, F, monetary, M. */
    public static ScoreDimension parse(String text) {
        if (text != null) {
            String value = text.trim().toUpperCase();
            for (ScoreDimension dimension : values()) {
                if (dimension.name().equals(value) || dimension.name().substring(0, 1).equals(value)) {
                    return dimension;
                }
            }
        }
        throw new IllegalArgumentException("A score must be recency, frequency or monetary but was " + text);
    }
}
