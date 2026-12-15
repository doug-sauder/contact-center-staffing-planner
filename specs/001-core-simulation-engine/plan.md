# Implementation Plan: Core Simulation Engine

**Branch**: `001-core-simulation-engine` | **Date**: 2026-12-10 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/001-core-simulation-engine/spec.md`

## Summary

A Java library, with a thin command-line wrapper, that takes a Scenario (JSON) and execution settings, validates the Scenario, runs the requested Replications one after another, and writes one Parquet file per Replication. That file is the Event History: a single table with one row per Event, ordered by sequence number, with the Scenario, seed, Replication index and schema version in the file metadata. The engine computes no metrics and keeps no database.

The approach, with reasons in [research.md](research.md):

- **Event-driven core.** A priority queue ordered by (instant, class, tie-break, arrival order) implements ORD-1 to ORD-5 directly. Routing is a deferred class-5 step per instant (ORD-3). Cancelled Events are invalidated in place and never recorded (ORD-6).
- **Integer clock.** The engine clock is a `long` *offset*: microseconds since *scheduledOpening*, so same-instant ties are exact and results do not vary between machines. The Event History records the offset (`offset_us`) and the local time of day (`time_of_day`, no date and no zone), so a client can query "08:00 to 09:00" directly. A Day is at most 24 hours, and an overnight Day is allowed.
- **Seeds and streams.** A Replication's seed derives from the base seed and its index with a fixed mixing function. Inside a Replication, separate random streams serve each Interval's arrivals and each of the four Call attributes. Each Call consumes exactly one draw from each attribute stream, which gives SIM-1, SIM-2 and SIM-3 by construction.
- **Output.** Events are buffered as primitive column arrays in memory and written once at the end of the Replication. Buffering is chosen for simplicity (the Parquet writer takes whole columns, and the nullable per-type columns are easiest to build up front) and because the volume is small (roughly 100,000 Events per Replication). The file is written to a temporary name and then renamed, so a failed Replication never leaves a partial file (FR-022); the rename provides this, not the buffering.
- **Verification.** Rule-by-rule hand-checkable Scenarios, property tests for invariants, and statistical tests against Erlang B, C and A reference formulas (SC-005). Sample metric queries run against the Parquet files with DuckDB, as `docs/product-concept.md` section 7 requires.

## Technical Context

**Language/Version**: Java 25 (LTS). The development machine has Temurin 25.0.3. Records, sealed interfaces and switch pattern matching are used; no preview features.

**Build**: Gradle (Kotlin DSL) through the Gradle wrapper, pinned to a release that supports Java 25 (9.1 or later). The Gradle 8.14 installed on the development machine cannot run on JDK 25, so it is not used.

**Runtime Dependencies**: `org.apache.parquet:parquet-hadoop` with the minimal Hadoop client classes it needs (Parquet writing); `com.fasterxml.jackson.core:jackson-databind` (Scenario JSON, run report); `info.picocli:picocli` (command line). Random numbers, the priority queue, logging (`java.util.logging`) and time handling use the JDK.

**Test Dependencies**: JUnit 5, AssertJ, `net.jqwik:jqwik` (property tests), `org.duckdb:duckdb_jdbc` (reading the written files and the sample metric queries), `org.apache.commons:commons-math3` (Student's t quantiles for SC-005 only).

**Static analysis**: Checkstyle, SpotBugs and `-Xlint:all -Werror` run in the build (constitution quality gates).

**Storage**: One Parquet file per Replication under a caller-supplied output directory. No database (docs/product-concept.md 4.1). The library trusts its caller and replaces a file of the same name. The CLI protects existing files: `run` refuses a non-empty output directory unless `--force` is given (research R-12).

**Testing**: JUnit 5. Deterministic logic is test-first; stochastic behavior is verified with statistical tests whose expected properties are established independently of the implementation, with justified tolerances (constitution II).

**Target Platform**: macOS and Linux with a Java 25 runtime. No platform-specific code.

**Project Type**: Library with a small CLI, packaged as one runnable JAR.

**Performance Goals**: Planning-level only (SC-008, constitution IV): 100 Replications of a typical day within 10 minutes on one process. Estimated at roughly 100,000 Events per Replication, which a JVM handles in well under a second; no optimization before correctness is established.

**Constraints**: Identical Event History table contents for the same Scenario and seed (SIM-1). No wall-clock reads, no iteration over hash-ordered collections where order matters, and no random draws in tie-breaks (ORD-4). Floating-point arithmetic uses `strictfp` semantics, which are the default since Java 17, so results do not vary between JVMs.

**Scale/Scope**: One Queue, up to a few hundred Agents, 48 to 96 Intervals, tens of thousands of Calls per Replication, hundreds of Replications per Ensemble. Memory per Replication is bounded by its Event count (primitive column arrays, one Replication at a time).

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Check | Status |
|---|---|---|
| I. Code Quality & Maintainability | Modules each have one named responsibility (see Project Structure). Section-heading comments in longer files. No speculative abstractions: the only extension point is the call source used by tests (R-9). | Pass |
| II. Test-First Development | Validation, boundary cases, seed reproducibility and every STF, ORD and queueing rule are deterministic and test-first. Tests verify specified behavior through the public interfaces (`Ccsim`, the CLI, the Parquet files) and the one documented test seam (R-9). Erlang comparison (SC-005) and arrival statistics are statistical tests whose expected values come from theory (Erlang formulas, Poisson and distribution moments), with justified tolerances, and no test depends on a particular pseudo-random sequence. Every functional requirement has at least one automated test (traced in the final task); defect fixes start with a regression test. Line coverage is not a merge gate. | Pass |
| III. User Experience Consistency | Validation errors name the violated rule (for example `8.5 Note 3`), what is wrong, and what to change; no stack traces for users. Schema version in every file; format changes are versioned. CLI and library use domain terms. | Pass |
| IV. Performance & Scalability | Performance is a design consideration (primitive column buffers, one write per Replication, independent Replications that can be parallelized later) but nothing is optimized early. Targets are not set beyond SC-008, which is already marked planning-level. | Pass |
| V. Observability & Simplicity | Structured log records per Ensemble and Replication (inputs, seed, counts, outcome, duration). New dependencies each have a present need (R-1, R-6). No parallelism, plugin system, database or schema-validation library until needed. | Pass |
| Quality Gates / Workflow | Spec exists; compile with warnings as errors, Checkstyle, SpotBugs and tests run in CI before merge. | Pass |

No violations, so Complexity Tracking is empty.

**Post-design re-check (after Phase 1)**: unchanged. The data model adds no abstraction beyond what the spec's entities require, and the contracts are the minimum needed for FR-001, FR-018, FR-021 and FR-023.

## Project Structure

### Documentation (this feature)

```text
specs/001-core-simulation-engine/
├── plan.md              # This file
├── research.md          # Phase 0: decisions and alternatives
├── data-model.md        # Phase 1: Scenario model, runtime state, Event History table
├── quickstart.md        # Phase 1: how to run and check the feature end to end
├── contracts/
│   ├── scenario.schema.json      # Scenario input
│   ├── event-history-schema.md   # Parquet table and file metadata
│   └── engine-interface.md       # Library and CLI interface, run report, errors
├── checklists/requirements.md
└── tasks.md             # Phase 2 (/speckit-tasks, not created here)
```

### Source Code (repository root)

```text
settings.gradle.kts
build.gradle.kts
gradle/ and gradlew          # wrapper
src/main/java/ccsim/
├── Ccsim.java                 # public entry points: loadScenario, runEnsemble, runReplication
├── scenario/
│   ├── Scenario.java          # records: Scenario, TimeFrame, QueueSpec, AgentSpec, BreakSpec
│   ├── Distribution.java      # sealed: Constant, Exponential, Lognormal, Unlimited
│   ├── ScenarioReader.java    # JSON to Scenario (Jackson), strict on unknown fields
│   └── ScenarioValidator.java # all pre-run checks, each tagged with its rule
├── random/
│   ├── SeedDerivation.java    # Replication seed and named stream seeds (SIM-1 to SIM-3)
│   ├── Sampler.java           # inverse-CDF sampling, one uniform per value
│   └── NormalQuantile.java    # inverse standard normal CDF (Wichura AS241)
├── arrivals/
│   ├── CallSource.java        # interface: next planned Call
│   └── PoissonCallSource.java # Poisson arrivals and Call attributes from the streams
├── time/
│   └── SimTime.java           # offset and time-of-day conversions
├── history/
│   ├── EventType.java         # Event catalog names and ordering metadata
│   ├── EventBuffer.java       # primitive column arrays, one row per Event
│   └── ParquetEventWriter.java# schema, file metadata, temp file then rename
├── engine/
│   ├── Scheduler.java         # priority queue, ordering classes, cancellation
│   ├── CallQueue.java         # waiting Calls, roster, capacity
│   ├── AgentState.java        # sessionState, activityState, flags
│   ├── ContactCenter.java     # receive, route, block, abandon; settle step (ORD-3)
│   ├── Staffing.java          # shifts, breaks, release rules (STF-1 to STF-10)
│   └── ReplicationRunner.java # runs one Replication to completion
├── run/
│   ├── EnsembleRunner.java    # seeds, per-Replication isolation, run report
│   └── RunReport.java
└── cli/
    └── Main.java              # `ccsim validate | run | rerun` (picocli)

src/test/java/ccsim/
├── unit/                      # validation, sampler, seeds, scheduler, each STF/ORD rule
├── scenarios/                 # small hand-checkable Scenarios with expected Event sequences
├── property/                  # invariants over random Scenarios (jqwik)
├── statistical/               # arrival statistics, Erlang B/C/A (SC-005), tagged "statistical"
└── queries/                   # DuckDB sample metric queries against written files
```

**Structure Decision**: a single Gradle module with one package tree under `src/main/java/ccsim`. The engine's behavior sits in `engine/`; what the outside world touches (Scenario in, files out) is in `scenario/`, `history/` and `cli/`. There is no separate service or frontend, because the spec excludes interfaces beyond programmatic invocation.

## Complexity Tracking

No constitution violations to justify.
