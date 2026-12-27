-- Adds one complete warehouse (one TPC-C scale unit) to an already loaded OLTP database.
-- Run as DWH_OLTP, normally through scripts/add-warehouse.ps1.
--
-- The row counts are those of a TPC-C warehouse: 10 districts, 100,000 stock rows, 30,000 customers and
-- 30,000 orders with 5 to 15 lines each. The data has the e-commerce shape of the first load.
--
--   * the warehouse gets the next free id, so every run adds one more
--   * its orders are dated after the newest existing order, spread over the next @BATCH_DAYS@ days,
--     so an incremental ETL run finds exactly these orders

SET SERVEROUTPUT ON;
SET FEEDBACK OFF;
WHENEVER SQLERROR EXIT FAILURE ROLLBACK;

DECLARE
    c_days CONSTANT PLS_INTEGER := @BATCH_DAYS@;
    v_id     NUMBER;
    v_start  DATE;
    v_city   VARCHAR2(20);
    v_region VARCHAR2(30);
    v_next   NUMBER;

    PROCEDURE print_totals(p_label VARCHAR2) IS
        v_warehouses NUMBER;
        v_customers  NUMBER;
        v_orders     NUMBER;
        v_lines      NUMBER;
    BEGIN
        SELECT COUNT(*) INTO v_warehouses FROM warehouse;
        SELECT COUNT(*) INTO v_customers FROM customer;
        SELECT COUNT(*) INTO v_orders FROM oorder;
        SELECT COUNT(*) INTO v_lines FROM order_line;
        DBMS_OUTPUT.PUT_LINE(RPAD(p_label, 8) || LPAD(v_warehouses, 12) || LPAD(v_customers, 12)
                             || LPAD(v_orders, 12) || LPAD(v_lines, 14));
    END;
BEGIN
    DBMS_OUTPUT.PUT_LINE(RPAD('OLTP', 8) || LPAD('Warehouses', 12) || LPAD('Customers', 12)
                         || LPAD('Orders', 12) || LPAD('Order lines', 14));
    print_totals('Before');

    SELECT MAX(w_id) + 1 INTO v_id FROM warehouse;
    SELECT TRUNC(MAX(o_entry_d)) + 1 INTO v_start FROM oorder;

    -- Warehouse and districts --------------------------------------------------------------------
    -- The same city list as in 01_enrich_oltp.sql.
    SELECT CASE MOD(v_id, 10)
               WHEN 0 THEN 'Istanbul' WHEN 1 THEN 'Ankara' WHEN 2 THEN 'Izmir' WHEN 3 THEN 'Bursa'
               WHEN 4 THEN 'Antalya' WHEN 5 THEN 'Adana' WHEN 6 THEN 'Konya' WHEN 7 THEN 'Gaziantep'
               WHEN 8 THEN 'Trabzon' ELSE 'Eskisehir' END,
           CASE MOD(v_id, 10)
               WHEN 0 THEN 'Marmara' WHEN 1 THEN 'Central Anatolia' WHEN 2 THEN 'Aegean' WHEN 3 THEN 'Marmara'
               WHEN 4 THEN 'Mediterranean' WHEN 5 THEN 'Mediterranean' WHEN 6 THEN 'Central Anatolia'
               WHEN 7 THEN 'Southeastern Anatolia' WHEN 8 THEN 'Black Sea' ELSE 'Central Anatolia' END
      INTO v_city, v_region FROM dual;

    INSERT INTO warehouse (w_id, w_ytd, w_tax, w_name, w_street_1, w_street_2, w_city, w_state, w_zip, w_region)
    VALUES (v_id, 300000, ROUND(DBMS_RANDOM.VALUE(0, 0.2), 4), DBMS_RANDOM.STRING('a', 8),
            DBMS_RANDOM.STRING('a', 15), DBMS_RANDOM.STRING('a', 15), v_city, 'TR', '123456789', v_region);

    INSERT INTO district (d_w_id, d_id, d_ytd, d_tax, d_next_o_id, d_name, d_street_1, d_street_2, d_city,
                          d_state, d_zip)
    SELECT v_id, LEVEL, 30000, ROUND(DBMS_RANDOM.VALUE(0, 0.2), 4), 3001, DBMS_RANDOM.STRING('a', 8),
           DBMS_RANDOM.STRING('a', 15), DBMS_RANDOM.STRING('a', 15), v_city, 'TR', '123456789'
      FROM dual CONNECT BY LEVEL <= 10;

    -- Stock: one row per product -----------------------------------------------------------------
    INSERT INTO stock (s_w_id, s_i_id, s_quantity, s_ytd, s_order_cnt, s_remote_cnt, s_data,
                       s_dist_01, s_dist_02, s_dist_03, s_dist_04, s_dist_05,
                       s_dist_06, s_dist_07, s_dist_08, s_dist_09, s_dist_10)
    SELECT v_id, i_id, 10 + ORA_HASH(v_id || '-' || i_id, 90), 0, 0, 0, info || info,
           info, info, info, info, info, info, info, info, info, info
      FROM (SELECT i_id, SUBSTR(RAWTOHEX(STANDARD_HASH(v_id || '-' || i_id, 'MD5')), 1, 24) AS info FROM item);

    -- Orders: 3,000 per district, dated in the order of their numbers. The customer comes from the same
    -- skewed distribution as in the first load. The first 2,100 of a district are delivered, as in TPC-C.
    INSERT INTO oorder (o_w_id, o_d_id, o_id, o_c_id, o_carrier_id, o_ol_cnt, o_all_local, o_entry_d,
                        o_payment_method)
    SELECT v_id, d.id, o.id,
           1 + FLOOR(3000 * POWER(ORA_HASH(v_id || '/' || d.id || '/' || o.id, 999999) / 1000000, 2.5)),
           CASE WHEN o.id <= 2100 THEN 1 + ORA_HASH(v_id || '+' || d.id || '+' || o.id, 9) END,
           5 + ORA_HASH(v_id || '*' || d.id || '*' || o.id, 10),
           1,
           v_start + FLOOR((o.id - 1) / 3000 * c_days)
                   + ORA_HASH(v_id || '-' || d.id || '-' || o.id, 86399) / 86400,
           CASE MOD(ORA_HASH(v_id || ':' || d.id || ':' || o.id, 99), 10)
               WHEN 0 THEN 'WALLET' WHEN 1 THEN 'BANK_TRANSFER' WHEN 2 THEN 'CASH_ON_DELIVERY'
               WHEN 3 THEN 'CASH_ON_DELIVERY' ELSE 'CREDIT_CARD' END
      FROM (SELECT LEVEL AS id FROM dual CONNECT BY LEVEL <= 10) d
     CROSS JOIN (SELECT LEVEL AS id FROM dual CONNECT BY LEVEL <= 3000) o;

    INSERT INTO new_order (no_w_id, no_d_id, no_o_id)
    SELECT o_w_id, o_d_id, o_id FROM oorder WHERE o_w_id = v_id AND o_carrier_id IS NULL;

    -- Order lines: priced with the product price, delivered one to seven days after the order ----
    INSERT INTO order_line (ol_w_id, ol_d_id, ol_o_id, ol_number, ol_i_id, ol_delivery_d, ol_amount,
                            ol_supply_w_id, ol_quantity, ol_dist_info)
    SELECT l.o_w_id, l.o_d_id, l.o_id, l.line_number, i.i_id,
           CASE WHEN l.o_carrier_id IS NOT NULL
                THEN l.o_entry_d + 1 + MOD(ORA_HASH(l.o_w_id || '-' || l.o_d_id || '-' || l.o_id, 6), 7) END,
           i.i_price * l.quantity, l.o_w_id, l.quantity,
           SUBSTR(RAWTOHEX(STANDARD_HASH(l.o_w_id || '-' || i.i_id, 'MD5')), 1, 24)
      FROM (SELECT o.o_w_id, o.o_d_id, o.o_id, o.o_carrier_id, o.o_entry_d, n.line_number,
                   1 + ORA_HASH(o.o_w_id || '-' || o.o_d_id || '-' || o.o_id || '-' || n.line_number, 99999) AS item_id,
                   1 + ORA_HASH(o.o_w_id || '/' || o.o_d_id || '/' || o.o_id || '/' || n.line_number, 9) AS quantity
              FROM oorder o
              JOIN (SELECT LEVEL AS line_number FROM dual CONNECT BY LEVEL <= 15) n ON n.line_number <= o.o_ol_cnt
             WHERE o.o_w_id = v_id) l
      JOIN item i ON i.i_id = l.item_id;

    -- Customers: 3,000 per district. They register before their first order; most of them live in the
    -- region of the warehouse.
    INSERT INTO customer (c_w_id, c_d_id, c_id, c_discount, c_credit, c_last, c_first, c_credit_lim, c_balance,
                          c_ytd_payment, c_payment_cnt, c_delivery_cnt, c_street_1, c_street_2, c_city, c_state,
                          c_zip, c_phone, c_since, c_middle, c_data, c_region)
    SELECT v_id, d.id, c.id, ROUND(DBMS_RANDOM.VALUE(0, 0.5), 4),
           CASE WHEN ORA_HASH(v_id || '-' || d.id || '-' || c.id, 9) = 0 THEN 'BC' ELSE 'GC' END,
           -- TPC-C builds last names from three syllables.
           s1.text || s2.text || s3.text,
           DBMS_RANDOM.STRING('a', 10), 50000, -10, 10, 1, 0,
           DBMS_RANDOM.STRING('a', 15), DBMS_RANDOM.STRING('a', 15), DBMS_RANDOM.STRING('a', 12), 'TR',
           '123456789', LPAD(ORA_HASH(c.id || '-' || d.id || '-' || v_id), 16, '0'),
           NVL(f.first_order, v_start) - ORA_HASH(v_id || '-' || d.id || '-' || c.id, 90),
           'OE', DBMS_RANDOM.STRING('a', 300),
           CASE WHEN MOD(ORA_HASH(v_id || '-' || d.id || '-' || c.id, 9), 10) < 7 THEN v_region
                ELSE CASE MOD(ORA_HASH(c.id || '-' || d.id, 6), 7)
                    WHEN 0 THEN 'Marmara' WHEN 1 THEN 'Aegean' WHEN 2 THEN 'Mediterranean'
                    WHEN 3 THEN 'Central Anatolia' WHEN 4 THEN 'Black Sea' WHEN 5 THEN 'Eastern Anatolia'
                    ELSE 'Southeastern Anatolia' END
           END
      FROM (SELECT LEVEL AS id FROM dual CONNECT BY LEVEL <= 10) d
     CROSS JOIN (SELECT LEVEL AS id FROM dual CONNECT BY LEVEL <= 3000) c
      JOIN (SELECT LEVEL - 1 AS n, DECODE(LEVEL - 1, 0, 'BAR', 1, 'OUGHT', 2, 'ABLE', 3, 'PRI', 4, 'PRES',
                   5, 'ESE', 6, 'ANTI', 7, 'CALLY', 8, 'ATION', 'EING') AS text
              FROM dual CONNECT BY LEVEL <= 10) s1 ON s1.n = MOD(FLOOR(c.id / 100), 10)
      JOIN (SELECT LEVEL - 1 AS n, DECODE(LEVEL - 1, 0, 'BAR', 1, 'OUGHT', 2, 'ABLE', 3, 'PRI', 4, 'PRES',
                   5, 'ESE', 6, 'ANTI', 7, 'CALLY', 8, 'ATION', 'EING') AS text
              FROM dual CONNECT BY LEVEL <= 10) s2 ON s2.n = MOD(FLOOR(c.id / 10), 10)
      JOIN (SELECT LEVEL - 1 AS n, DECODE(LEVEL - 1, 0, 'BAR', 1, 'OUGHT', 2, 'ABLE', 3, 'PRI', 4, 'PRES',
                   5, 'ESE', 6, 'ANTI', 7, 'CALLY', 8, 'ATION', 'EING') AS text
              FROM dual CONNECT BY LEVEL <= 10) s3 ON s3.n = MOD(c.id, 10)
      LEFT JOIN (SELECT o_d_id, o_c_id, MIN(o_entry_d) AS first_order
                   FROM oorder WHERE o_w_id = v_id GROUP BY o_d_id, o_c_id) f
        ON f.o_d_id = d.id AND f.o_c_id = c.id;

    UPDATE customer SET c_email = LOWER(c_first) || '.' || LOWER(c_last) || '.' || c_w_id || c_d_id || c_id
                                  || '@mail.example'
     WHERE c_w_id = v_id;

    -- One payment per customer, booked when the customer registered ------------------------------
    INSERT INTO history (h_c_id, h_c_d_id, h_c_w_id, h_d_id, h_w_id, h_date, h_amount, h_data)
    SELECT c_id, c_d_id, c_w_id, c_d_id, c_w_id, c_since, 10, DBMS_RANDOM.STRING('a', 20)
      FROM customer WHERE c_w_id = v_id;

    COMMIT;

    -- The shop service takes the ids of its own warehouses from this sequence, so it must be ahead.
    LOOP
        SELECT seq_warehouse_id.NEXTVAL INTO v_next FROM dual;
        EXIT WHEN v_next >= v_id;
    END LOOP;

    print_totals('After');
    DBMS_OUTPUT.PUT_LINE('Warehouse ' || v_id || ' (' || v_city || ') is added. Its orders are dated '
                         || TO_CHAR(v_start, 'YYYY-MM-DD') || ' to '
                         || TO_CHAR(v_start + c_days - 1, 'YYYY-MM-DD') || '.');
END;
/

EXIT;
