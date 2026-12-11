-- Gives the orders of a new TPC-C workload run the same e-commerce shape as the first load.
-- Run as DWH_OLTP after a workload run that was started on an already loaded database.
--
-- Only orders without a payment method are touched: the first enrichment gave every older order one, and
-- BenchBase leaves it empty. Running the script again therefore changes nothing.
--
--   * the new orders are dated after the newest existing order, spread over the next @BATCH_DAYS@ days
--   * they get a payment method, a customer from a skewed distribution and priced order lines
--
-- The customer skew is weaker than in the first load (exponent 1.6 instead of 2.5), so customers who ordered
-- rarely before now order again. That moves their recency and frequency, and with them the segments.

SET SERVEROUTPUT ON;
WHENEVER SQLERROR EXIT FAILURE ROLLBACK;

DEFINE batch_days = @BATCH_DAYS@

-- Dates and customers ------------------------------------------------------------------------------------------
MERGE INTO oorder o
USING (
    SELECT n.o_w_id, n.o_d_id, n.o_id,
           n.o_id / MAX(n.o_id) OVER (PARTITION BY n.o_w_id, n.o_d_id) AS progress,
           (SELECT TRUNC(MAX(e.o_entry_d)) FROM oorder e WHERE e.o_payment_method IS NOT NULL) AS last_day
      FROM oorder n
     WHERE n.o_payment_method IS NULL
) s
ON (o.o_w_id = s.o_w_id AND o.o_d_id = s.o_d_id AND o.o_id = s.o_id)
WHEN MATCHED THEN UPDATE SET
    o.o_entry_d = s.last_day + 1
                  + FLOOR(s.progress * (&batch_days - 1))
                  + ORA_HASH(s.o_w_id || '-' || s.o_d_id || '-' || s.o_id, 86399) / 86400,
    o.o_c_id = 1 + FLOOR(3000 * POWER(ORA_HASH(o.o_w_id || '/' || o.o_d_id || '/' || o.o_id || '/b', 999999) / 1000000, 1.6));

-- Order lines of the new orders: delivery date, and a price of product price times quantity ---------
UPDATE order_line ol SET
    ol_amount = (SELECT i.i_price FROM item i WHERE i.i_id = ol.ol_i_id) * ol.ol_quantity,
    ol_delivery_d = (
        SELECT o.o_entry_d + 1 + MOD(ORA_HASH(ol.ol_w_id || '-' || ol.ol_d_id || '-' || ol.ol_o_id, 6), 7)
          FROM oorder o
         WHERE o.o_w_id = ol.ol_w_id AND o.o_d_id = ol.ol_d_id AND o.o_id = ol.ol_o_id
           AND o.o_carrier_id IS NOT NULL)
 WHERE EXISTS (SELECT 1 FROM oorder o
                WHERE o.o_w_id = ol.ol_w_id AND o.o_d_id = ol.ol_d_id AND o.o_id = ol.ol_o_id
                  AND o.o_payment_method IS NULL);

-- The payment method is written last: it marks an order as enriched ----------------------------------
UPDATE oorder SET o_payment_method = CASE MOD(ORA_HASH(o_w_id || ':' || o_d_id || ':' || o_id, 99), 10)
        WHEN 0 THEN 'WALLET'
        WHEN 1 THEN 'BANK_TRANSFER'
        WHEN 2 THEN 'CASH_ON_DELIVERY'
        WHEN 3 THEN 'CASH_ON_DELIVERY'
        ELSE 'CREDIT_CARD'
    END
 WHERE o_payment_method IS NULL;

COMMIT;

SELECT 'Orders: ' || COUNT(*) || ', newest order: ' || TO_CHAR(MAX(o_entry_d), 'YYYY-MM-DD') FROM oorder;

EXIT;
