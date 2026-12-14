# Quickstart: Core Simulation Engine

How to run the engine and check that it works end to end. Interfaces are in [contracts/engine-interface.md](contracts/engine-interface.md); the output table is in [contracts/event-history-schema.md](contracts/event-history-schema.md).

## Prerequisites

- Java 25 (a Temurin or other OpenJDK 25 build)
- From the repository root: `./gradlew build -x statistical` builds `build/libs/ccsim.jar` and runs the fast tests
- The DuckDB command-line tool (`duckdb`) for the queries below

## 1. Run a small Ensemble

Create `scenario.json` (one Queue, three Agents, one break, a two-hour day in 30-minute Intervals). Use the structure in `contracts/scenario.schema.json`.

```
alias ccsim='java -jar build/libs/ccsim.jar'
ccsim validate scenario.json
ccsim run scenario.json --replications 5 --seed 42 --out out/demo
```

Expected: exit code 0; `out/demo/` holds `rep-00000.parquet` to `rep-00004.parquet`; the report lists five successes with their seeds.

## 2. Check reproducibility (SIM-1, SC-001)

Run the same command into a second directory and compare the tables (not the file bytes, which include the engine version):

```
ccsim run scenario.json --replications 5 --seed 42 --out out/demo2
duckdb -c "select count(*) from ((select * from 'out/demo/rep-00002.parquet' except select * from 'out/demo2/rep-00002.parquet') union all (select * from 'out/demo2/rep-00002.parquet' except select * from 'out/demo/rep-00002.parquet'))"
```

Expected: 0 rows differ.

## 3. Check comparability (SIM-2, SIM-3, SC-002, SC-010)

Copy the Scenario, change only an Agent's shift end or *skill*, and run both with the same seed. Then compare the CC Received Call rows:

```
select call_id, offset_us, patience_s, complexity_s, prescribed_alert_time_s, required_wrap_up_time_s
from 'out/demo/rep-00000.parquet' where event = 'CC Received Call' order by seq
```

Expected: identical results from both runs.

## 4. Query the output (US6, SC-006)

With DuckDB, no engine involved:

```
-- Calls by outcome
select event, count(*) from 'out/demo/rep-00000.parquet'
where event in ('CC Blocked Call','CC Routed Call','CC Queued Call') group by event;

-- Calls received from 08:00 up to 09:00 (local time of day)
select count(*) from 'out/demo/rep-00000.parquet'
where event = 'CC Received Call' and time_of_day >= time '08:00' and time_of_day < time '09:00';

-- Wait Time of answered Calls (arrival to answer)
select avg(a.offset_us - r.offset_us) / 1e6 as asa_s
from 'out/demo/rep-00000.parquet' r
join 'out/demo/rep-00000.parquet' a using (call_id)
where r.event = 'CC Received Call' and a.event = 'Agent Answered Call';
```

Further sample queries (Service Level per Interval, Queue Length over time, Agent state durations) are in `src/test/java/ccsim/queries/` and must pass before this feature is done (`docs/product-concept.md` section 7).

## 5. Reject an invalid Scenario (US5, SC-007)

Remove every Agent's full-length shift from a Scenario with unlimited patience and run `ccsim validate`. Expected: exit code 1, a message naming rule `8.5 Note 3`, and no files written.

## 6. Failure isolation (SC-009)

The test suite injects a failure into one Replication of a five-Replication run. Expected: exit code 2, four files intact and readable, the failed index, seed and reason in the report, and no partial file for the failed one.

## 7. Full verification

```
./gradlew build                       # compile with warnings as errors, Checkstyle, SpotBugs, all tests except 'statistical'
./gradlew statisticalTest             # Erlang B, C and A (SC-005); slower
```
