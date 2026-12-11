-- Keeps what each segmentation run found, so that two runs can be compared after new orders were loaded.
-- Run as DWH_OLAP.

-- The size and the value of every RFM segment as it was when the run finished. customer_segment only holds the
-- newest run, so this table is the memory of the earlier ones.
CREATE TABLE rfm_segment_history (
    run_id            NUMBER        NOT NULL REFERENCES segmentation_run (run_id),
    segment           VARCHAR2(30)  NOT NULL,
    customers         NUMBER        NOT NULL,
    avg_monetary      NUMBER(14,2)  NOT NULL,
    total_revenue     NUMBER(16,2)  NOT NULL,
    CONSTRAINT pk_rfm_segment_history PRIMARY KEY (run_id, segment)
);

-- Quality of the K-Means result of a run: the silhouette score on a sample of the customers.
CREATE TABLE segmentation_quality (
    run_id            NUMBER        NOT NULL PRIMARY KEY REFERENCES segmentation_run (run_id),
    silhouette        NUMBER(7,4)   NOT NULL,
    sample_size       NUMBER        NOT NULL
);

-- Read-only access for the report API, like every table of this schema (see V7). The account may not exist.
DECLARE
    v_count NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_count FROM all_users WHERE username = 'DWH_READER';
    IF v_count > 0 THEN
        EXECUTE IMMEDIATE 'GRANT SELECT ON rfm_segment_history TO dwh_reader';
        EXECUTE IMMEDIATE 'GRANT SELECT ON segmentation_quality TO dwh_reader';
    END IF;
END;
/
