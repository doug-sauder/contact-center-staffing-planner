# Research: Core Simulation Engine

Each entry gives the decision, the reason, and what was rejected. No `NEEDS CLARIFICATION` items remain.

## R-1. Language, build and dependencies

- **Decision**: Java 25 (LTS), built with Gradle (Kotlin DSL) through the wrapper. Runtime dependencies: Apache Parquet (`parquet-hadoop`), Jackson (`jackson-databind`), picocli. Everything else is the JDK.
- **Why**: The language is the project owner's choice. The engine is event-driven and stateful, which maps well to records, enums, sealed interfaces and a plain event loop. A typical Replication has about 100,000 Events, which a JVM runs in well under a second, so SC-008 is met without optimization. JDK 25 is installed on the development machine. The Gradle installed there (8.14) cannot run on JDK 25, so the wrapper pins a release that can (9.1 or later).
- **Dependencies, one reason each**: Parquet is the decided storage format (R-6). Jackson reads the Scenario JSON and writes the run report, and rejects unknown fields so a misspelled parameter cannot become a hidden default (FR-001). picocli gives the three CLI commands argument parsing and usage messages without hand-written parsing.
- **Rejected**: A JSON Schema validation library (the rules are domain rules with rule IDs and cross-field checks, which hand-written validation expresses better; the schema in `contracts/` documents structure only). SLF4J and a logging backend (`java.util.logging` is enough, R-11). Lombok and similar code generators (records cover the need).

## R-2. Simulation clock

- **Decision**: The engine clock is a `long` *offset*: microseconds since *scheduledOpening*. Scheduled times (shift, break, closing) convert exactly. Sampled durations are rounded to the nearest microsecond when sampled. The Event History records each Event twice: `offset_us` (the offset, used for ordering and duration arithmetic) and `time_of_day` (Parquet `TIME`, microseconds, no zone: `(scheduledOpening + offset) mod 24 h`, used for queries such as 08:00 to 09:00). The Scenario has no date; a Day is at most 24 hours, so `time_of_day` is unique within the Day even when the Day passes midnight. The drain after closing can run past 24 hours from opening, where `time_of_day` repeats; queries that must exclude that tail filter on `offset_us`. Warm start and 24x7 operation are out of scope (domain model 11); every Replication starts empty. The `long` offset could go negative to support a warm-up period later. Daylight-saving changes are not modelled: the Day is a naive local timeline, and a client shifts the *callVolume* curve instead.
- **Why**: The ordering rules depend on exact ties (a Wrap-up ending at the instant a break falls due, an arrival at a shift start). Floating-point sums can miss a tie by one unit in the last place. Integers make ties exact and SIM-1 portable. A microsecond is far below any contact-center measurement.
- **Rejected**: Floating-point seconds (tie errors). `java.time` objects in the hot loop (slower and easy to misorder; they are used only at the edges, to read the Scenario and to write the `time_of_day` column). Fractions (exact but slow, and unnecessary). A calendar `TIMESTAMP` (it would need a date in the Scenario and tie every Ensemble to a calendar day; a time of day plus the offset serves queries without one). `time_of_day` extended past 24:00 for overnight Days (standard time types cannot hold it, and queries would need custom handling).

## R-3. Event ordering and scheduler

- **Decision**: A `java.util.PriorityQueue` with a comparator over `(time, class, tiebreak, insertion_order)`, where `class` is the ORD-2 class (1 to 7) and `tiebreak` is Agent identity for Agent Events and Call arrival index for Call Events (ORD-4). Class 5 routing is a single "settle" entry per instant, created when an Agent becomes available or a Call is queued; when it fires, it pairs waiting Calls with available Agents until one side runs out (ORD-3). A new Event at the current instant goes into the same heap, so a lower-numbered class runs next (ORD-2). Each Event processed gets the next sequence number (ORD-1). Staffing Events within class 4 are ordered by a sub-rank (Agent Became Ready, then login and join, then break due, then shift end), then by Agent identity.
- **Cancellation (ORD-6)**: Each scheduled entry holds a mutable token. State changes that void it set the token to cancelled, and the scheduler discards it on pop without recording anything. Cases: abandonment when a Call is routed, a deferred break when the shift ends, and the end of a break that a release cuts short.
- **Why**: This is the most direct reading of Section 7. Lazy cancellation is simpler than removing entries from the heap.
- **Rejected**: Per-class queues (more code for the same order). Recording and later voiding cancelled Events (forbidden by ORD-6).

## R-4. Seeds and random streams

- **Decision**:
  - Replication seed: `seed = mix(base_seed, replication_index)`, where `mix` is the SplitMix64 finalizer applied to the base seed combined with the index. It is a `long`, stored in the file, and a Replication can be rerun from this seed alone (FR-005).
  - Within a Replication, each stream's `long` seed is `mix(seed, stream_id)`, where `stream_id` is a fixed constant per stream: `patience`, `complexity`, `alert`, `wrapup`, and, for arrivals, the Interval index. Each stream is a `java.util.SplittableRandom` (its algorithm is specified by the JDK, so a given seed gives the same values on every JVM). A change to one distribution cannot shift another stream.
  - Arrivals: within Interval *i*, with its own stream, draw exponential gaps with mean `intervalLength / callVolume[i]` from the Interval's start, and keep each arrival that falls before the Interval ends. By the memoryless property this is exactly a Poisson process with a constant rate in the Interval, and it needs no Poisson sampler. Changing one Interval's volume does not move arrivals in other Intervals. A volume of zero gives no arrivals. Arrival times depend only on the time frame and *callVolume* (SIM-2).
  - Call attributes: the *k*-th Call in arrival order takes the *k*-th draw from each attribute stream. Every Call consumes exactly one uniform draw from each stream, whether or not the Call is queued, answered or blocked, and whatever the family (a Constant or Unlimited distribution still consumes its draw). Values come from the draw by inverse CDF. This gives SIM-3, and it also makes values move smoothly when a distribution's parameters change (a common-random-numbers benefit that no rule requires).
- **Why**: Satisfies SIM-1 to SIM-3 by construction, not by testing alone. Gives `docs/implementation-decisions.md` IMPL-010 its concrete form.
- **Rejected**: One shared stream (an Agent or Queue setting could change consumption and move arrivals). Sampling patience only for queued Calls (breaks SIM-3, and the domain model forbids it). `java.util.Random` (weaker generator, and its sequence from a seed is less well suited to seed mixing). `ThreadLocalRandom` (cannot be seeded).

## R-5. Distribution sampling

- **Decision**: A uniform `u` in the open interval (0, 1) is made from 53 random bits as `((bits) + 0.5) / 2^53`, so inverse CDFs are always finite. Constant returns the value. Exponential: `-mean * ln(1 - u)`. Lognormal from mean *m* and standard deviation *s*: with `sigma^2 = ln(1 + s^2/m^2)` and `mu = ln(m) - sigma^2/2`, the value is `exp(mu + sigma * z)` where `z` is the inverse standard normal CDF of `u`. The JDK has no inverse normal CDF, so `NormalQuantile` implements Wichura's algorithm AS241 (accurate to about 1e-16) and is tested against published values. Unlimited (patience only) returns infinity. A sampled duration is rounded to the nearest microsecond (R-2).
- **Why**: One draw per value, in every family (R-4). No library is needed at runtime.
- **Rejected**: `RandomGenerator.nextExponential()` and `nextGaussian()` (their draw consumption is not one uniform per value). Commons Math at runtime (a dependency for one function).

## R-6. Event History table and storage

- **Decision**: One Parquet file per Replication, one table, one row per Event, ordered by sequence number, with a nullable column for each field that applies to only some Event types (clarified in the spec; docs/product-concept.md 4.1). Buffer all columns in memory as primitive arrays (`long[]`, `double[]`, and dictionary codes for text) and write once at Replication end, to `rep-NNNNN.parquet.tmp`, then move it into place with an atomic rename. The file is written with the Apache Parquet Java library through its `OutputFile` interface on a local path, with a custom write support for the schema. File metadata holds the Scenario (as JSON), Scenario *id*, Replication index, Replication seed, base seed, schema version, and engine version. Compression: `zstd`. Columns are described in [contracts/event-history-schema.md](contracts/event-history-schema.md).
- **Why**: One table lets a query replay a whole Replication in order (ORD-1) with no joins. Writing to a temporary file and then renaming it atomically means a failed Replication never leaves a partial file (FR-022); this holds whether or not events are buffered. Buffering is chosen for simplicity: the Parquet writer takes whole columns, and the nullable per-type columns are easiest to build up front. It is affordable because memory use is bounded by one Replication's Event count (roughly 100,000 Events).
- **Open detail settled**: the product concept asked whether to write at the end or in row groups as the Replication runs. End-of-Replication is chosen for simplicity and because the Event count is small enough, not because FR-022 requires it: streaming row groups to the temporary file would satisfy FR-022 equally. Row-group streaming can be added later if a Scenario ever needs it, without changing the file format.
- **Cost and fallback**: The Parquet Java library needs a small part of the Hadoop client at runtime (configuration classes), which adds jar size but no running service. If that proves troublesome, the fallback is the DuckDB JDBC driver with its appender and `COPY ... TO ... (FORMAT parquet, KV_METADATA ...)`; the file format and the contracts do not change. DuckDB is used in tests either way.
- **Rejected**: A database (decided against). One table per Event type (queries would need to merge tables to restore order). JSON as the stored form (larger, slower to query; kept only as a possible later export).

## R-7. Interface

- **Decision**: The class `ccsim.Ccsim` offers static methods `loadScenario`, `runEnsemble` and `runReplication`; `runEnsemble` returns a run report (one entry per Replication: index, seed, status, file path or failure reason). A CLI in the same JAR wraps them: `ccsim run scenario.json --replications N --seed S --out DIR`, `ccsim validate scenario.json`, and `ccsim rerun`. Details in [contracts/engine-interface.md](contracts/engine-interface.md).
- **Why**: FR-023 requires only programmatic invocation. The product concept places a public API in feature 002 and says a public API designed too early may need rework. The CLI gives a person a way to run the engine and gives tests a stable entry point.
- **Rejected**: A web service now (belongs with 002; avoids committing to an API shape too early).

## R-8. Replication isolation and failure handling

- **Decision**: Replications run sequentially in one JVM. Each runs inside its own error boundary: an exception in one is logged with its index and seed, recorded in the run report, and the next Replication runs (spec FR-022 as clarified). Because the file is written last and renamed, a failure before then leaves no file. Nothing is shared between Replications except the immutable Scenario.
- **Parallelism**: not built. Replications are independent, so an executor over Replications can be added later without changing results (FR-008). The constitution asks us not to add it before it is needed.

## R-9. Testing seam for coincident Events

- **Decision**: `ReplicationRunner` takes a `CallSource` (an interface that yields the planned Calls in arrival order). The default, `PoissonCallSource`, uses the streams of R-4. Tests pass a fixed list of Calls with explicit arrival instants and attributes. The seam is a public overload `Ccsim.runReplication(scenario, seed, callSource, outputFile)` (and a matching constructor on `ReplicationRunner`), documented as a test seam. It is public because the tests live in other packages and constitution II asks tests to use stable interfaces. It is not part of the Scenario or the CLI.
- **Why**: Some rules (ORD-2, ORD-3, ORD-5) concern ties with a random arrival and cannot be produced by seeds on demand. The spec assumes a seam outside the Scenario.
- **Rejected**: Adding recorded arrivals to the Scenario (out of scope per the spec).

## R-10. Validation of statistical correctness (SC-005)

- **Decision**: Reference implementations of Erlang B, C and A live in the test sources (Erlang A computed with a numerically stable recursion, checked against a direct summation at small sizes). The validation suite fixes its base seed and, for each metric and middle Interval, compares the formula value to a Student's-t confidence interval across Replications at significance 0.001/K (Bonferroni), then checks that the interval is narrow enough, exactly as SC-005 states. On failure the response follows the spec's Assumptions. These tests carry a JUnit tag `statistical`, so the quick build can skip them and the full build runs them.
- **Why**: Constitution II requires tests of statistical properties for stochastic behavior, with expected properties established independently of the implementation (here, the Erlang formulas) and justified tolerances (here, the Bonferroni-adjusted significance level). Commons Math supplies the t quantiles, in test scope only.

## R-11. Logging

- **Decision**: `java.util.logging` with key=value message fields. One record at Ensemble start (Scenario id, Replication count, base seed), one per Replication (index, seed, Event count, Call counts by disposition, duration, outcome), one at Ensemble end. No per-Event logging.
- **Why**: Constitution V asks for traceable inputs, decisions and outputs; per-Event logging would duplicate the Event History.

## R-12. Output location and existing files

- **Decision**: Files are named `rep-00007.parquet` (index zero-padded to five digits) inside the caller's output directory. The library API creates the directory if missing and replaces a file of the same name without checking; the caller is responsible for giving different Ensembles different directories. The CLI adds safeguards: `run` refuses an output directory that exists and is not empty, and `rerun` refuses an `--out` file that exists, unless `--force` is given. With `--force`, the CLI replaces only the files it writes (`rep-NNNNN.parquet` and the run report, which is always written inside the output directory) and never deletes anything else. A refusal is a usage error (exit code 3) that names the directory or file and says to choose another location or pass `--force`. The catalog that tracks Ensembles belongs to feature 002.
- **Why**: Keeps the engine free of any registry. A person at a command line can mistype `--out` and overwrite an earlier Ensemble, and a replaced file is not always identical to the old one, because the Scenario or seed may have changed. A program calling the API chooses its directories deliberately, so the library does not second-guess it.
