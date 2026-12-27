#!/bin/bash
# Fills the OLTP schema once. A marker table is written at the very end, so an interrupted load starts over
# and a finished one is skipped on every later start.
#
# With SEED_MODE=batch it adds a new batch of orders to a loaded database instead: BenchBase runs its transaction
# workload again (BATCH_SECONDS) and the new orders are dated after the existing ones (BATCH_DAYS days).
#
# With SEED_MODE=warehouse it adds one complete warehouse with its own customers, stock and orders (BATCH_DAYS days).
set -euo pipefail

DB_HOST="${DB_HOST:-oracle-db}"
DB_PORT="${DB_PORT:-1521}"
SCALE_FACTOR="${SCALE_FACTOR:-10}"
WORKLOAD_SECONDS="${WORKLOAD_SECONDS:-120}"
SEED_MODE="${SEED_MODE:-initial}"
BATCH_SECONDS="${BATCH_SECONDS:-60}"
BATCH_DAYS="${BATCH_DAYS:-30}"
TERMINALS="${TERMINALS:-8}"
CONNECT="dwh_oltp/${OLTP_PASSWORD}@//${DB_HOST}:${DB_PORT}/FREEPDB1"
SQL=/opt/sqlcl/bin/sql

run_sql() {
    printf '%s\nexit\n' "$1" > /tmp/query.sql
    "$SQL" -S "$CONNECT" @/tmp/query.sql
}

echo "Waiting for the database..."
for attempt in $(seq 1 60); do
    if run_sql "select 1 from dual;" > /dev/null 2>&1; then break; fi
    sleep 5
done

LOADED=false
if run_sql "select 'MARKER_FOUND' from user_tables where table_name = 'SEED_STATE';" | grep -q MARKER_FOUND; then
    LOADED=true
fi

if [ "$SEED_MODE" = "batch" ]; then
    if [ "$LOADED" = false ]; then
        echo "There is no loaded OLTP data to add a batch to. Run the initial load first."
        exit 1
    fi
    sed -e "s|@DB_HOST@|${DB_HOST}|" -e "s|@DB_PORT@|${DB_PORT}|" -e "s|@OLTP_PASSWORD@|${OLTP_PASSWORD}|"         -e "s|@SCALE_FACTOR@|${SCALE_FACTOR}|" -e "s|@TERMINALS@|${TERMINALS}|"         -e "s|@WORKLOAD_SECONDS@|${BATCH_SECONDS}|"         -e "s|<weights>45,43,4,4,4</weights>|<weights>45,47,0,4,4</weights>|" /seed/tpcc_oracle.xml > /tmp/tpcc.xml
    # The enrichment gave customers new orders, so BenchBase's OrderStatus (it expects every customer to have
    # an order) would stop the run. It has weight 0 here; the other four transaction types run as before.
    echo "Running a new transaction workload for ${BATCH_SECONDS} seconds..."
    java -jar benchbase.jar -b tpcc -c /tmp/tpcc.xml --execute=true
    echo "Dating the new orders over ${BATCH_DAYS} days after the newest order..."
    sed -e "s|@BATCH_DAYS@|${BATCH_DAYS}|" /seed/02_enrich_new_orders.sql > /tmp/02_enrich_new_orders.sql
    "$SQL" -S "$CONNECT" @/tmp/02_enrich_new_orders.sql
    echo "The batch is loaded."
    exit 0
fi

if [ "$SEED_MODE" = "warehouse" ]; then
    if [ "$LOADED" = false ]; then
        echo "There is no loaded OLTP data to add a warehouse to. Run the initial load first."
        exit 1
    fi
    echo "Adding a new warehouse with its customers, stock and orders..."
    sed -e "s|@BATCH_DAYS@|${BATCH_DAYS}|" /seed/03_add_warehouse.sql > /tmp/03_add_warehouse.sql
    "$SQL" -S "$CONNECT" @/tmp/03_add_warehouse.sql
    exit 0
fi

if [ "$LOADED" = true ]; then
    echo "The OLTP data is already loaded."
    exit 0
fi

sed -e "s|@DB_HOST@|${DB_HOST}|" -e "s|@DB_PORT@|${DB_PORT}|" -e "s|@OLTP_PASSWORD@|${OLTP_PASSWORD}|" \
    -e "s|@SCALE_FACTOR@|${SCALE_FACTOR}|" -e "s|@TERMINALS@|${TERMINALS}|" \
    -e "s|@WORKLOAD_SECONDS@|$(( WORKLOAD_SECONDS > 0 ? WORKLOAD_SECONDS : 1 ))|" \
    /seed/tpcc_oracle.xml > /tmp/tpcc.xml

echo "Creating and loading TPC-C with ${SCALE_FACTOR} warehouses..."
java -jar benchbase.jar -b tpcc -c /tmp/tpcc.xml --create=true --load=true

if [ "$WORKLOAD_SECONDS" -gt 0 ]; then
    echo "Running the transaction workload for ${WORKLOAD_SECONDS} seconds..."
    java -jar benchbase.jar -b tpcc -c /tmp/tpcc.xml --execute=true
fi

echo "Enriching the data for e-commerce analysis..."
"$SQL" -S "$CONNECT" @/seed/01_enrich_oltp.sql

run_sql "create table seed_state (loaded_at timestamp default systimestamp not null, scale_factor number not null);
insert into seed_state (scale_factor) values (${SCALE_FACTOR});
commit;"
echo "OLTP data is ready."
