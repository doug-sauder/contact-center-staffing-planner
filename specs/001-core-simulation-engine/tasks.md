---

description: "Task list for Core Simulation Engine"
---

# Tasks: Core Simulation Engine

**Input**: Design documents from `/specs/001-core-simulation-engine/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/ (`scenario.schema.json`, `event-history-schema.md`, `engine-interface.md`), quickstart.md. Domain rules (STF-n, ORD-n, SIM-n, 8.x, 5.x) are in `docs/domain-model.md`; implementation decisions (IMPL-nnn) are in `docs/implementation-decisions.md`. Read the rule text there before implementing a task that cites it.

**Tests**: INCLUDED. The constitution (principle II) requires tests to verify specified behavior through stable interfaces (`Ccsim`, the CLI, the Parquet files, and the `CallSource` test seam), not implementation details. Deterministic logic is test-first: write the test, run it, see it fail *for the expected reason* (an assertion about the behavior, not a compile error or a missing class: add a stub first if needed), then implement. Stochastic behavior (arrival statistics, Erlang B/C/A) gets statistical tests whose expected values come from theory, not from the implementation, with a justified tolerance stated in each test; no test may depend on a particular pseudo-random sequence. Every defect fix starts with a regression test that fails before the fix. Line coverage is not a merge gate; instead the final task checks that every FR and SC has an automated test. Statistical tests carry the JUnit tag `statistical` and run only under `./gradlew statisticalTest`.

**Traceability**: Every test method has (a) a Javadoc sentence in plain English saying what behavior it checks and why it matters, and (b) a `@Covers` annotation (`test/testing/Covers.java`) naming the requirements it verifies: `FR-nnn` and `SC-nnn` from spec.md, `SIM-n`, `AGT-n`, `STF-n`, `ORD-n` from the domain model, and `§8.n` for Scenario sections. A test of a helper that has no requirement of its own uses `@Covers(internal = "reason, naming the requirement it supports")`. The Gradle task `traceabilityReport` (part of `check`; `gradle/traceability.gradle.kts`) fails the build on a test without Javadoc or `@Covers`, or with an unknown identifier, and writes the matrix to `build/reports/traceability.md`. Requirements that no automated test can verify are listed with a reason in `traceability-exemptions.txt`. Each test task below names the requirements it covers in a `Covers:` clause; when a later test task has no clause yet, add one before writing the test.

**Organization**: Tasks are grouped by user story. All stories are in one Gradle module; all paths are relative to the repository root.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependency on an incomplete task)
- **[Story]**: US1 to US6, from spec.md
- Java package root: `src/main/java/ccsim/` (abbreviated `main/` below); tests: `src/test/java/ccsim/` (abbreviated `test/`)

## Story map (from spec.md)

| Story | Title | Priority |
|---|---|---|
| US1 | Run an Ensemble and obtain Event Histories | P1 (MVP) |
| US2 | Reproduce and compare Replications | P1 |
| US3 | Agents follow the Staffing Policy | P1 |
| US4 | Calls follow the Queueing Policy and Event Ordering | P1 |
| US5 | Reject invalid Scenarios before running | P2 |
| US6 | Query the Event History for ad hoc metrics | P2 |

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Gradle project, dependencies, quality gates

- [X] T001 Create the Gradle (Kotlin DSL) project: `settings.gradle.kts` (root name `ccsim`), `build.gradle.kts`, and the Gradle wrapper pinned to 9.1 or later (JDK 25 support). Set the Java toolchain to 25. Create empty source roots `src/main/java/ccsim/` and `src/test/java/ccsim/` with the package folders from plan.md (`scenario`, `random`, `arrivals`, `time`, `history`, `engine`, `run`, `cli`; tests: `unit`, `scenarios`, `property`, `statistical`, `queries`).
- [X] T002 In `build.gradle.kts` add runtime dependencies `org.apache.parquet:parquet-hadoop` (plus the minimal Hadoop client classes it needs), `com.fasterxml.jackson.core:jackson-databind`, `info.picocli:picocli`; and test dependencies JUnit 5, AssertJ, `net.jqwik:jqwik`, `org.duckdb:duckdb_jdbc`, `org.apache.commons:commons-math3`. Use current stable versions that run on Java 25.
- [X] T003 [P] In `build.gradle.kts` configure `-Xlint:all -Werror` for `compileJava` and `compileTestJava`, Checkstyle (config in `config/checkstyle/checkstyle.xml`), and SpotBugs, all wired into `check`. No suppressed errors.
- [X] T004 [P] In `build.gradle.kts` configure the `test` task to exclude JUnit tag `statistical`, add a `statisticalTest` task that runs only that tag, and configure the shadow/fat-JAR so `./gradlew build` produces a runnable `build/libs/ccsim.jar` with `ccsim.cli.Main` as main class. Add a placeholder `Main` class if needed so the JAR builds.
- [X] T005 [P] Add a CI workflow `.github/workflows/build.yml` that runs `./gradlew build` on JDK 25 (compile with warnings as errors, Checkstyle, SpotBugs, tests excluding `statistical`).
- [X] T006 [P] Add `.gitignore` entries for `build/`, `.gradle/`, `out/` (keep existing entries; `.odt` files must stay uncommitted).

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Scenario model, time, randomness, scheduler and event-history plumbing that every story needs

**⚠️ CRITICAL**: No user story work can begin until this phase is complete

### Tests first (write, run, see fail)

- [X] T006a Add test traceability: `test/testing/Covers.java` (the `@Covers` annotation), `gradle/traceability.gradle.kts` (task `traceabilityReport`, wired into `check`, with `-PstrictCoverage` to fail on any requirement without a test), and `traceability-exemptions.txt`. See **Traceability** in the Tests paragraph above.
- [X] T007 [P] Unit test `test/unit/SimTimeTest.java`: offset to time-of-day conversion `(scheduledOpening + offset_us) mod 24 h`; time-of-day to offset `(t − scheduledOpening) mod 24 h` (opening 22:00, shift start 02:00 gives 4 h); for *scheduledShiftEnd* and *scheduledClosing* an offset of 0 reads as 24 h; whole-microsecond handling. Covers: §8.1, FR-018, FR-003, FR-009.
- [X] T008 [P] Unit test `test/unit/SeedDerivationTest.java`: Replication seed is a pure function of (base seed, index); different indices give different seeds; named stream seeds (per-Interval arrival stream, one stream per Call attribute) are pure functions of (Replication seed, stream name/index) and distinct from each other; no collisions across a sample of indices and streams. Do not pin particular seed values (constitution II). Covers: FR-005, FR-006, FR-007, FR-008, FR-016, SIM-1, SIM-2.
- [X] T009 [P] Unit test `test/unit/NormalQuantileTest.java`: inverse standard normal CDF (Wichura AS241) against reference values at 0.5, 0.975, 0.999, 1e-10 and symmetry. Internal (supports FR-004: Lognormal sampling); no requirement of its own.
- [X] T010 [P] Unit test `test/unit/SamplerTest.java`: inverse-CDF sampling consumes exactly one uniform per value; Constant returns its value; Exponential `-mean·ln(1−u)`; Lognormal built from mean and standard deviation (derive μ and σ of the underlying normal) with standard deviation 0 giving the constant mean; Unlimited gives `+Infinity`; every sampled duration is rounded to a whole microsecond as required by the Event History contract. Covers: FR-004, FR-016, FR-018, FR-006, SIM-1, SIM-3, §8.6.
- [X] T011 [P] Unit test `test/unit/SchedulerTest.java`: entries pop ordered by (time, class, tiebreak, insertion order); cancelled entries are skipped and never returned; cancelling after pop is a no-op; ties with equal keys keep insertion order. Covers: ORD-1, ORD-2, ORD-3, ORD-4, ORD-6, FR-014, FR-015, FR-009, SIM-1.

### Implementation

- [ ] T012 [P] Create the Scenario records in `main/scenario/Scenario.java`: `Scenario(id, timeFrame, queue, callVolume, agents)`, `TimeFrame(scheduledOpening, intervalLength, intervalCount)`, `QueueSpec(identity, capacity, patienceDistribution, alertTimeDistribution, complexityDistribution, wrapUpTimeDistribution)` with `capacity` an integer ≥ 0 or `null` for unlimited, `AgentSpec(identity, skill, queues, scheduledShiftStart, scheduledShiftEnd, breaks)`, `BreakSpec(scheduledStart, duration, earlyStartAllowance)`. Immutable records; scheduled times held as times of day (no date, no zone); *intervalLength* is a whole number of seconds. Field names as in `contracts/scenario.schema.json`.
- [ ] T013 [P] Create the sealed `Distribution` interface in `main/scenario/Distribution.java` with records `Constant(value)`, `Exponential(mean)`, `Lognormal(mean, standardDeviation)`, `Unlimited()`. Constraints are enforced by the validator (US5), not here.
- [ ] T014 [P] Implement `main/time/SimTime.java` (makes T007 pass): offset ↔ time-of-day conversions in microseconds, `scheduledClosing` offset, the 24 h reading of offset 0 for end times.
- [ ] T015 [P] Implement `main/random/NormalQuantile.java` (Wichura AS241; makes T009 pass).
- [ ] T016 [P] Implement `main/random/SeedDerivation.java` (makes T008 pass): a fixed 64-bit mixing function (for example SplitMix64) deriving the Replication seed from (base seed, index) and named stream seeds from (Replication seed, stream id). Record the chosen function in a class comment, because changing it changes every result.
- [ ] T017 Implement `main/random/Sampler.java` (makes T010 pass; depends on T013, T015): one uniform draw per sampled value, inverse-CDF for each family, results rounded to whole microseconds.
- [ ] T018 [P] Implement `main/scenario/ScenarioReader.java`: Jackson JSON → `Scenario`, strict on unknown fields and missing required fields (missing field is an error, never a default, FR-001), canonical key order available for writing the Scenario back as JSON for file metadata. Parse errors raise `ScenarioException` (create `main/scenario/ScenarioException.java` holding a list of violation messages, each with rule tag, what is wrong and what to do). Structure per `contracts/scenario.schema.json`. Depends on T012, T013.
- [ ] T019 [P] Implement `main/history/EventType.java`: enum of the 15 Events in the domain-model catalog with their exact names (for example `CC Received Call`), the actor type of each, and which entity columns each populates (table "Population by Event" in `contracts/event-history-schema.md`).
- [ ] T020 [P] Implement `main/engine/Scheduler.java` (makes T011 pass): priority queue over entries `(time: long µs offset, class: 1..7, tiebreak, insertionOrder, payload, cancelled)` with a cancellation handle; ordering classes per data-model.md "Ordering classes (ORD-2)"; no randomness in tie-breaks (ORD-4).
- [ ] T021 Implement `main/history/EventBuffer.java`: primitive column arrays (long `seq`, `offset_us`; time-of-day derived; dictionary indices for strings; nullable per-type columns with null flags or sentinel handled explicitly; doubles for the five attribute columns), growable, one row per Event, `seq` starting at 1 and increasing in processing order (ORD-1). Test it in `test/unit/EventBufferTest.java` first (rows round-trip, nulls preserved, `+Infinity` patience preserved and distinct from null). Depends on T019.

**Checkpoint**: Foundation ready. User story work can begin.

---

## Phase 3: User Story 1 - Run an Ensemble and obtain Event Histories (Priority: P1) 🎯 MVP

**Goal**: Given a Scenario and execution settings, run Replications and write one Parquet Event History per Replication, with a coherent life for every Call and every Agent.

**Independent Test**: Run a small Scenario (one Queue, a few Agents with shifts and a break, modest Call Volume) for several Replications. Each yields one file; every Call is received then exactly one of blocked, abandoned, or answered-and-completed; every Agent who logged in has logged out.

### Tests for User Story 1 (write first, see fail)

- [ ] T022 [P] [US1] Unit test `test/unit/PoissonCallSourceTest.java`: with a fixed seed, arrivals lie in `[0, scheduledClosing)` offsets only (ORD-5, half-open); zero *callVolume* gives no arrivals; the arrival rate changes exactly at Interval boundaries (a zero Interval between two busy Intervals has no arrivals, and an arrival is counted in the Interval that contains it); an Interval's arrivals depend only on its own stream; each Call carries four sampled attributes consuming exactly one draw from each attribute stream (FR-016).
- [ ] T023 [P] [US1] Unit test `test/unit/ParquetEventWriterTest.java`: write an `EventBuffer`, read back with DuckDB JDBC; column names, types and nullability match `contracts/event-history-schema.md` (INT64, TIME micros not UTC-adjusted, dictionary STRING, DOUBLE); file metadata keys `ccsim.schema_version` (0), `ccsim.engine_version`, `ccsim.scenario_id`, `ccsim.scenario`, `ccsim.base_seed`, `ccsim.replication_index`, `ccsim.seed`; file written to a temporary name then renamed; a writer failure leaves no partial file (FR-022).
- [ ] T024 [P] [US1] Scenario test `test/scenarios/BasicDayTest.java`: tiny hand-checkable Scenario using the test `CallSource` seam (R-9) with fixed Calls and Constant distributions (one Agent, one Call): assert the exact Event sequence from login to logout, `seq` 1..n, `offset_us` and `time_of_day` values, and that the five Call attribute columns are populated only on the Events named in the contract (CC Received Call records its Queue and the four sampled attributes; CC Routed Call records the selected Agent and `required_talk_time_s`; US1 scenario 5). Add scenario methods: a Call still waiting at *scheduledClosing* is resolved after closing and the Replication ends only when every Call is resolved and every Agent has logged out (US1 scenario 4); zero *callVolume* in every Interval gives a history with only Agent Events; a Scenario with no Agents and finite patience queues Calls and then abandons them.
- [ ] T025 [P] [US1] Property test `test/property/LifecycleInvariantsTest.java` (jqwik): over random valid small Scenarios, every Call has exactly one final outcome (*Blocked*, *Abandoned* or *Completed*), every Agent who logged in logged out, `seq` strictly increasing, `offset_us` non-decreasing (SC-003). Create a small jqwik generator for valid Scenarios in `test/property/ScenarioGenerators.java`.
- [ ] T026 [P] [US1] Integration test `test/scenarios/EnsembleRunTest.java`: `Ccsim.runEnsemble` with 5 Replications writes `rep-00000.parquet` to `rep-00004.parquet`, each with its Scenario id, replication index and seed in the metadata; the report lists 5 successes; the output directory is created if missing; an existing file of the same name is replaced. FR-017: the output directory holds only the `rep-NNNNN.parquet` files and the optional run report, and no file or column holds a metric, summary or aggregate (the table has exactly the columns in the contract).
- [ ] T027 [P] [US1] Integration test `test/scenarios/FailureIsolationTest.java`: inject a failure into Replication 2 of 5 through a test hook; assert the other four files are intact and readable, no file (and no temporary file) exists for index 2, and the report names the index, seed and reason, and says the Replication can be rerun with `rerun` (FR-022, SC-009).

### Implementation for User Story 1

- [ ] T028 [P] [US1] Implement `main/arrivals/CallSource.java` (interface: next planned Call as `(arrivalOffset, callId, callerId, patience, complexity, prescribedAlertTime, requiredWrapUpTime)`; the only extension point, used by tests, R-9).
- [ ] T029 [US1] Implement `main/arrivals/PoissonCallSource.java` (makes T022 pass; depends on T016, T017, T028): Poisson process with rate *callVolume*[i] / *intervalLength* in Interval i from that Interval's own stream; each Call draws exactly one value from each of the four attribute streams (patience, complexity, alert time, wrap-up time); Call identity is the 1-based arrival index; arrivals only in `[0, scheduledClosing)`.
- [ ] T030 [P] [US1] Implement `main/engine/AgentState.java`: `sessionState` (*Logged Out*, *Logged In*), `activityState` (*Inactive*, *Ready*, *Not Ready*, *Alerting*, *Busy*, *Wrap-up*), `readySince`, `notReadyPending`, `logoutPending`, `currentCall`, `breakState`, `waitingBreaks` per data-model.md section 2. An impossible transition raises an internal error (defect, never recorded as an Event, R-8).
- [ ] T031 [P] [US1] Implement `main/engine/CallQueue.java`: FIFO of *Queued* Calls, roster of Agents, capacity check; membership changes update both sides in one function (IMPL-006).
- [ ] T032 [US1] Implement `main/history/ParquetEventWriter.java` (makes T023 pass; depends on T021): Parquet schema per `contracts/event-history-schema.md`, key-value metadata, write to a temporary name in the output directory then atomic rename.
- [ ] T033 [US1] Implement `main/engine/ContactCenter.java` baseline behavior (depends on T020, T021, T028, T030, T031): receive a Call (class 7) and record `CC Received Call` with the four attributes; route to the longest-idle Ready Agent (`CC Routed Call` with `required_talk_time_s` = complexity ÷ skill, then alerting for the prescribed alert time, then `Agent Answered Call`); queue when none is available and the Queue is not full (`CC Queued Call`); block only when the Queue is full (`CC Blocked Call`, then Caller released); abandonment at patience expiry (class 6) with the abandonment token cancelled on answer (ORD-6); `Caller Released Call` at the end of Talk Time (class 1); `Agent Completed Wrap-Up` (class 3). The exact rules, including settle-step deferral (class 5), are completed and verified in US4.
- [ ] T034 [US1] Implement `main/engine/Staffing.java` baseline behavior (depends on T030, T031): schedule each Agent's shift start (login, join Queue) and shift end (leave Queue, shift ended, logout) as class-4 entries; breaks and the release rules are completed and verified in US3.
- [ ] T035 [US1] Implement `main/engine/ReplicationRunner.java` (depends on T029, T033, T034, T032): run one Replication from opening until the Scheduler is empty (all Calls resolved and all Agents logged out, including the drain after closing, FR-009), then write the file. Takes a `CallSource` through a public constructor and the public overload `Ccsim.runReplication(scenario, seed, callSource, outputFile)` (R-9, documented as a test seam) and a failure-injection hook for T027. Makes T024 and T025 pass.
- [ ] T036 [P] [US1] Implement `main/run/RunReport.java` per data-model.md section 4 (`scenario_id`, `base_seed`, `requested`, `succeeded`, `failed`, and per Replication `index`, `seed`, `status`, `path`, `event_count`, `error`, `duration_s`) with JSON output (`run-report.json`).
- [ ] T037 [US1] Implement `main/run/EnsembleRunner.java` (depends on T035, T036): run Replications 0..N−1 in order, each with a seed from `SeedDerivation`, each isolated (a failure is caught, recorded with index, seed and reason, and the loop continues); creates the output directory; writes `rep-NNNNN.parquet`; optionally writes `run-report.json` in the directory. Structured log records (`java.util.logging`) per Ensemble and per Replication with inputs, seed, event count, outcome and duration. Makes T026 and T027 pass.
- [ ] T038 [US1] Implement the public entry points in `main/Ccsim.java`: `loadScenario(Path)` and `loadScenario(String)` (reader only for now; the validator is wired in by T056), `runEnsemble(scenario, replications, baseSeed, outputDir)`, an overload without `baseSeed` that picks one and states it in the report, and `runReplication(scenario, seed, outputFile)`. Signatures per `contracts/engine-interface.md`.
- [ ] T039 [P] [US1] Implement the CLI in `main/cli/Main.java` (picocli): subcommands `run SCENARIO.json --replications N [--seed S] --out DIR [--report NAME] [--force]` and `rerun SCENARIO.json --seed REPLICATION_SEED --out FILE.parquet [--force]` (`validate` arrives in US5); `run` refuses a non-empty `--out` and `rerun` refuses an existing file without `--force`; with `--force` only files the command writes are replaced; `--report` must be a plain file name (a path separator is a usage error); exit codes 0, 2, 3 as in the contract (exit 1 arrives with US5). Test in `test/unit/CliTest.java` (write first).

**Checkpoint**: US1 is functional: Scenario in, Parquet files out, coherent lives, failure isolation. Rules are only baseline until US3 and US4.

---

## Phase 4: User Story 2 - Reproduce and compare Replications (Priority: P1)

**Goal**: Same Scenario and seed gives identical tables (SIM-1); Scenarios differing only in non-demand settings see identical arrivals (SIM-2) and identical Call attributes (SIM-3).

**Independent Test**: Run the same Scenario twice with the same seed and compare tables; run two Scenarios differing only in Agent schedules, *skill* or *capacity* with the same seed and compare CC Received Call rows.

### Tests for User Story 2

- [ ] T040 [P] [US2] Test `test/scenarios/ReproducibilityTest.java`: run the same Scenario and base seed twice into two directories; read both files with DuckDB and assert the tables are identical (not the bytes, which include the engine version); assert the Replication seed equals the one stored in file metadata and that two Replications of the same Ensemble differ (US2 scenario 4); and that `rerun`-style `Ccsim.runReplication` from that seed reproduces Replication k exactly (FR-005, SC-001).
- [ ] T041 [P] [US2] Test `test/scenarios/ComparabilityTest.java`: for pairs of Scenarios differing only in (a) Agent shift ends, (b) Agent *skill*, (c) Queue *capacity*, (d) Agent breaks, run with the same seed; assert every CC Received Call row has identical `offset_us`, `patience_s`, `complexity_s`, `prescribed_alert_time_s`, `required_wrap_up_time_s` (SC-002, SC-010). Include a case where *capacity* changes cause Calls to be blocked, which must not shift later Calls' attributes.
- [ ] T042 [P] [US2] Test `test/scenarios/ReplicationIndependenceTest.java`: Replication k's table is identical whether run alone, first, last, or after a failed Replication (FR-008).
- [ ] T043 [P] [US2] Property test `test/property/DeterminismTest.java` (jqwik): for random valid Scenarios and seeds, two runs give identical tables.

### Implementation for User Story 2

- [ ] T044 [US2] Run T040 to T043 against the US1 implementation. For each defect they expose, first add a regression test that fails for the defect (constitution II), then fix it in `main/random/`, `main/arrivals/PoissonCallSource.java` or the engine: no wall-clock reads, no iteration over hash-ordered collections where order matters (use insertion-ordered or sorted structures), each Call consumes exactly one draw from each attribute stream whether or not it is later blocked or abandoned.
- [ ] T045 [P] [US2] Statistical test `test/statistical/ArrivalStatisticsTest.java` (tag `statistical`): across many Replications, arrival counts per Interval have mean *callVolume*[i] and variance close to the mean (Poisson), and inter-arrival times within an Interval are consistent with exponential at the Interval's rate; tolerance by a stated confidence level, with its justification documented in the test.
- [ ] T046 [P] [US2] Statistical test `test/statistical/AttributeDistributionTest.java` (tag `statistical`): sampled *patience*, *complexity*, *prescribedAlertTime* and *requiredWrapUpTime* match their configured Constant, Exponential and Lognormal mean and standard deviation, with the tolerance justified in the test (for example a confidence level on the sample mean).

**Checkpoint**: US1 and US2 pass: results are reproducible and comparable.

---

## Phase 5: User Story 3 - Agents follow the Staffing Policy (Priority: P1)

**Goal**: Agents follow the Staffing Policy of domain model 6.2: login and joining at *scheduledShiftStart* (the schedule's Events, not an STF rule); breaks (STF-1 to STF-5: start when Ready, start after Wrap-up, full duration, one at a time, not taken after shift end); shift end and release (STF-6 to STF-10: work in hand finished, release before closing, stay until the Queue is empty at closing, drain, overtime as logged-in time).

**Independent Test**: One focused Scenario per rule using the test `CallSource` seam; assert the exact Events.

### Tests for User Story 3 (write first, see fail)

One test class per group, each with one method per rule and a comment naming the rule. Read the rule text in `docs/domain-model.md` section 6.2 (and IMPL-001, IMPL-002, IMPL-003, IMPL-004, IMPL-007, IMPL-008, IMPL-009 in `docs/implementation-decisions.md`) before writing.

- [ ] T047 [P] [US3] `test/scenarios/StaffingShiftStartTest.java`: at *scheduledShiftStart* the Agent gets `Agent Logged In` then `Agent Joined Queue` (domain model 6.2 schedule Events, not an STF rule) and is then *Ready* and available to a Call arriving at that same instant (ORD-5, Class 4 before Class 7); an Agent with *scheduledShiftStart* = opening logs in at offset 0; two Agents starting at the same instant are processed by Agent identity (ORD-4).
- [ ] T048 [P] [US3] `test/scenarios/StaffingBreakTest.java`, one method per rule: STF-1 a *Ready* Agent gets `Agent Became Not Ready` when the break is due, which is *scheduledStart* minus *earlyStartAllowance* (allowance 0: at *scheduledStart*; allowance > 0: early); STF-2 an Agent *Alerting*, *Busy* or in *Wrap-up* when the break is due gets `Agent Requested Not Ready`, and the break starts (`Agent Became Not Ready`) when Wrap-up ends even if Calls are waiting, so it may start after *scheduledStart* (IMPL-001), including the Wrap-up-ends-at-the-instant-the-break-is-due case (ORD-3); STF-3 the break lasts its full duration from its actual start, whether it started early or late, ending with `Agent Became Ready` (IMPL-007); STF-4 a second break due while one is pending or in progress waits and starts at once when the first ends, with no `Agent Became Ready` between them and no Call routed in between (IMPL-008); STF-5 a break not started when the shift ends is not taken and leaves no Event (IMPL-009, ORD-6).
- [ ] T049 [P] [US3] `test/scenarios/StaffingShiftEndTest.java`, one method per rule: STF-6 the end of the shift never interrupts a Call (an Agent *Alerting*, *Busy* or in *Wrap-up* finishes the Call and Wrap-up before `Agent Logged Out`); STF-7 a shift ending before closing releases a *Ready* or *Not Ready* Agent at once (`Shift Ended`, `Agent Left Queue`, `Agent Logged Out`), cuts a break in progress short with no `Agent Became Ready` for the cancelled break end (ORD-6), and an Agent on a Call stops receiving new Calls at once, goes *Inactive* at the end of Wrap-up and then logs out (AGT-5, AGT-6, IMPL-002, IMPL-003), tested for release while *Alerting*, while *Busy* and while in *Wrap-up*; an Agent whose *scheduledShiftEnd* is at an instant has left or is finishing the Call in hand before a Call arriving at that instant (ORD-5); STF-8 a shift ending at closing keeps the Agent joined until no Calls are waiting and the Agent is not *Alerting*, *Busy* or in *Wrap-up*, a break in progress runs to its end unless the Queue becomes empty first, in which case the Agent is released and the break cut short (IMPL-004); STF-9 Calls waiting at closing keep Agents working: an Agent finishing Wrap-up or a break goes *Ready* and is routed the next Call, and the Replication ends with every Call resolved and every Agent logged out; STF-10 the Event History records `Shift Ended` and `Agent Logged Out` for overtime so the overtime interval can be queried (the Utilization calculation itself belongs to later features).
- [ ] T050 [P] [US3] Property test `test/property/AgentStateInvariantsTest.java` (jqwik): every Agent's Events follow the lifecycle in domain model 5.2.1.3 (logged in, joined, … left, logged out); no Agent is Alerting or Busy while Not Ready; breaks never overlap in time.

### Implementation for User Story 3

- [ ] T051 [US3] Complete `main/engine/Staffing.java` (depends on T047 to T049): shift start and end entries, break due, break start with `earlyStartAllowance`, pending-Not-Ready flag, deferred break start after Wrap-up, `waitingBreaks` back-to-back handling, break end, release rules before and at closing, with the class-4 sub-ranking from data-model.md (break end, login and join, break due, shift end and release) and Agent-identity tie-break.
- [ ] T052 [US3] Update `main/engine/AgentState.java` and `main/engine/ContactCenter.java` so Wrap-up completion, Talk Time end and Queue-empty events hand control to `Staffing` for pending breaks and pending logout (IMPL-001, IMPL-002) without recording any Event for a transition that did not happen. Makes T047 to T050 pass.

**Checkpoint**: US3 complete: STF-1 to STF-10 each have a hand-checked example (SC-004).

---

## Phase 6: User Story 4 - Calls follow the Queueing Policy and Event Ordering (Priority: P1)

**Goal**: Routing on arrival, queueing, blocking, longest-idle Agent, FIFO Calls (6.1); coincident Events processed in the order of ORD-1 to ORD-6; results agree with Erlang B, C and A.

**Independent Test**: Hand-checkable Scenarios (capacity zero, no Agents, unlimited patience with a closing Agent, Constant distributions) with exact Events, plus statistical comparison with Erlang reference formulas.

### Tests for User Story 4 (write first, see fail)

- [ ] T053 [P] [US4] `test/scenarios/QueueingPolicyTest.java`: capacity 0 with no free Agent blocks every Call; Call arriving with a Ready Agent is routed immediately and never queued; blocking only when the Queue is full; longest-idle Agent selected (equal `readySince` falls back to Agent identity, ORD-4); FIFO Call selection; Agent unavailable (Not Ready) does not receive Calls; *requiredTalkTime* = *complexity* ÷ *skill* for Agents of *skill* 2.0 and 0.5, with *prescribedAlertTime* and *requiredWrapUpTime* unchanged by *skill* (US4 scenario 7), and the same Call answered by Agents of different *skill* in two runs differs only through *skill* (US2 scenario 6); a Call that is blocked or routed on arrival still records all four sampled attributes (SIM-3); zero-length alerting, talk or wrap-up (zero *prescribedAlertTime*, *complexity* or *requiredWrapUpTime*) put the Events at one instant, ordered by class and then `seq`; a Scenario with no Agents and *capacity* zero blocks every Call; unlimited patience Calls wait until an Agent at closing serves them (8.5 Note 3).
- [ ] T054 [P] [US4] `test/scenarios/EventOrderingTest.java` (uses the `CallSource` seam, R-9): one method per rule, with Events placed at the same instant: class order 1 to 7 (ORD-2); routing deferred to the settle step once the instant has settled (ORD-3); tie-break by Agent identity or Call arrival index (ORD-4); an arrival at the instant an Agent's shift starts finds the Agent available, and an arrival at the instant an Agent's shift ends finds the Agent already left or finishing the Call in hand (ORD-5, Class 4 before Class 7); a queued Call's patience expiry coinciding with an Agent becoming available is routed, not abandoned (ORD-2, ORD-3); an Agent whose Agent Joined Queue and break-due time coincide never becomes available (ORD-3); the half-open arrival window (an arrival at *scheduledClosing* is not an arrival, one at opening is) is tested at the arrival-generation level in T022, not here; a patience expiry cancelled by an answer at the same instant records no abandonment, and a cancelled Event never affects later behavior (ORD-6, FR-015); `seq` is increasing in processing order (ORD-1). Rules that depend on a random Call arrival coinciding with another Event are covered here through the seam (SC-004).
- [ ] T055 [P] [US4] Statistical tests (tag `statistical`) in `test/statistical/ErlangBTest.java`, `ErlangCTest.java`, `ErlangATest.java`: configure each Scenario described in domain model Section 10 (constant arrival rate, exponential service and patience as applicable, enough Intervals that middle Intervals are steady), run many Replications, compute from Event History with DuckDB the blocking probability (B), probability of waiting and mean Wait Time (C), and abandonment probability (A), and check each middle Interval against the formula value using a Student's t confidence interval (`commons-math3`) as specified in SC-005. Add the reference formulas in `test/statistical/ErlangFormulas.java` with their own known-value unit test `test/unit/ErlangFormulasTest.java`.

### Implementation for User Story 4

- [ ] T056 [US4] Complete `main/engine/ContactCenter.java` (depends on T053, T054): ordering classes 1 to 7 as in data-model.md; the settle step (class 5) that pairs waiting Calls with available Agents once per instant after classes 1 to 4 (ORD-3), FIFO Call and longest-idle Agent selection, Queue capacity check at arrival (class 7) counting only Calls that remain after the settle step has run for earlier instants, abandonment via cancellable entries (class 6, ORD-6), arrivals only in the half-open window (ORD-5). Makes T053 and T054 pass.
- [ ] T057 [US4] Run `./gradlew statisticalTest` for T055. If agreement fails, find the cause (for example sampling bias, off-by-one Interval boundaries, microsecond rounding), add a deterministic regression test that fails for it where one can be built, and fix it in `main/` rather than loosening the tolerance. Record in the test class comment the replication counts used.

**Checkpoint**: US1 to US4 pass: the engine's behavior matches the domain model.

---

## Phase 7: User Story 5 - Reject invalid Scenarios before running (Priority: P2)

**Goal**: Every violation of a validation rule is reported before any Replication runs, each naming its rule, what is wrong and what to change.

**Independent Test**: Submit one invalid Scenario per rule; each is rejected with a message naming the rule, and no file is produced.

### Tests for User Story 5 (write first, see fail)

- [ ] T058 [P] [US5] `test/unit/ScenarioValidatorTest.java`: one invalid Scenario per rule in data-model.md section 1 (rules 1 to 7: 8.1 *intervalLength*/*intervalCount* positive and the Day ≤ 24 hours; 8.2 *callVolume* length and non-negative values; 8.4, 8.6 capacity and distribution families and values, `unlimited` only for patience, all values finite; 8.5 unique identities, *skill* > 0, *queues* names the Queue, shift start ≥ opening, shift end > start and ≤ closing; 8.5 Note 2 breaks within the shift, no overlap, `scheduledStart − earlyStartAllowance ≥ scheduledShiftStart`, *duration* > 0, *earlyStartAllowance* ≥ 0; 8.5 Note 3 termination; whole microseconds). For each: the message contains the rule tag, the offending name and a corrective instruction. Also: a valid Scenario passes; an overnight Day (opening 22:00) with a shift start at 02:00 passes; a Scenario with two problems reports both (all violations, not the first); unknown JSON fields and missing required fields are violations.
- [ ] T059 [P] [US5] `test/scenarios/ValidationBeforeRunTest.java`: an invalid Scenario given to `Ccsim.loadScenario` throws `ScenarioException` listing all violations and writes nothing; no Replication starts (SC-007).
- [ ] T060 [P] [US5] Extend `test/unit/CliTest.java`: `ccsim validate SCENARIO.json` exits 0 for a valid Scenario and 1 for an invalid one, printing the message format shown in `contracts/engine-interface.md` with no stack trace; `run` on an invalid Scenario exits 1 and writes no files; unreadable file or bad arguments exit 3.

### Implementation for User Story 5

- [ ] T061 [US5] Implement `main/scenario/ScenarioValidator.java` (makes T058 pass; depends on T012, T013, T014): all pre-run checks, each tagged with its rule (for example `[8.5 Note 3]`), collecting every violation. Comparisons on offsets via `SimTime`. Message style: what is wrong and what to do, naming the Queue or Agent identity, as in the example in `contracts/engine-interface.md`.
- [ ] T062 [US5] Wire the validator into `Ccsim.loadScenario` in `main/Ccsim.java` so it throws one `ScenarioException` with all violations (makes T059 pass), and add the `validate` subcommand and exit code 1 to `main/cli/Main.java` (makes T060 pass). Format the CLI error output as in the contract: `Scenario "<id>" is invalid (<n> problems):` followed by one indented line per violation.
- [ ] T063 [P] [US5] Add example valid and invalid Scenario JSON files under `src/test/resources/scenarios/` (one valid small day matching the quickstart, one invalid file per rule) and make T058 to T060 read them where convenient.

**Checkpoint**: US5 complete: invalid Scenarios never run.

---

## Phase 8: User Story 6 - Query the Event History for ad hoc metrics (Priority: P2)

**Goal**: Every Baseline Metric of domain model Section 9 can be computed from the Event History files and Scenario with ordinary queries (DuckDB), without the engine.

**Independent Test**: From stored files and the Scenario alone, compute the baseline Call-based and time-based metrics.

### Tests (these are the deliverable: sample queries that must pass)

- [ ] T064 [P] [US6] `test/queries/CallMetricsQueryTest.java`: using small hand-checkable Replications written by the engine, run DuckDB queries for calls received, offered, answered, abandoned and blocked per Interval and for the whole Day; Service Level per Interval; mean Wait Time (arrival to answer) of answered Calls; abandonment and blocking rates; Calls received 08:00 up to 09:00 by `time_of_day`. Also (US6 scenarios 4 and 5): AHT grouped by *complexity* band (join the `CC Received Call` row's `complexity_s` to the Call's `Agent Answered Call` and `Caller Released Call` rows by `call_id`), by *patience* band, and by answering Agent (`agent_id`); a second metric definition (for example a different Service Level Threshold) applied to the same file without rerunning. Period rules (domain model 9.2): the Calls of a Period are those whose arrival is in the Period, so a Call arriving in one Interval and finishing in the next counts in the first; a Day Measurement pools the Day's Calls and is not an average of Interval Measurements; ASA and AHT with no Completed Calls are undefined (NULL), not zero. Use the running example of domain model 9.2.1 (five Calls, Agents A and B, capacity 2) as a fixture, written as fixed Calls through the `CallSource` seam, and assert its published values. Assert exact expected values. Read the metric definitions in domain model Section 9 first.
- [ ] T065 [P] [US6] `test/queries/QueueLengthQueryTest.java`: Queue Length over time from `CC Queued Call`, `CC Routed Call` and abandonment Events (a query that builds the step function and its time-weighted average per Interval).
- [ ] T066 [P] [US6] `test/queries/AgentStateQueryTest.java`: Agent state durations (Ready, Not Ready, Inactive, Alerting, Busy, Wrap-up) per Agent and per Interval, with a span that crosses a Period boundary clipped to each Period (domain model 9.2) and the Day's time-based Measurements excluding the drain after closing from the Agent Events plus the Call Events that put an Agent into Alerting, Busy and Wrap-up; occupancy and utilization; shift and break time. Assert totals reconcile with the shift length.
- [ ] T067 [P] [US6] `test/queries/EnsembleQueryTest.java`: a single DuckDB query across all files in an Ensemble directory (`read_parquet('out/*/rep-*.parquet', filename = true)`, or using the file metadata) that aggregates a metric across Replications, demonstrating that no database or engine is needed (SC-006). Test our files and query, not DuckDB's glob handling (constitution II, third-party dependencies).
- [ ] T068 [US6] If any metric in T064 to T067 cannot be computed from the table, first keep the failing query test as the regression test, then adjust the Event History contract and writer minimally (for example an additional column), update `specs/001-core-simulation-engine/contracts/event-history-schema.md` in the same change, and tell the maintainer. The table is intended to be sufficient as designed (data-model.md section 3), so expect no change.
- [ ] T069 [P] [US6] Add the sample queries as plain `.sql` files under `docs/sample-queries/` (one per metric group, copied from the tests so they cannot drift) and reference them from `README.md`.

**Checkpoint**: All six stories work independently and together.

---

## Phase 9: Polish & Cross-Cutting Concerns

- [ ] T070 [P] Performance check (SC-008, planning-level only): a test or script `test/statistical/TypicalDayPerformanceTest.java` (tag `statistical`) runs 100 Replications of a typical day (one Queue, 100 Agents, 48 half-hour Intervals, about 10,000 Calls) and asserts completion within 10 minutes (the SC-008 limit, which is already planning-level, serves as the justified threshold). Do not optimize unless it fails.
- [ ] T071 [P] Walk through `specs/001-core-simulation-engine/quickstart.md` end to end on a clean checkout (build, steps 1 to 7). Fix any command, file name or expected output that is wrong, in the code or in the quickstart.
- [ ] T072 [P] Add the quickstart's example `scenario.json` to the repository at `docs/examples/scenario.json` (one Queue, three Agents, one break, two-hour day in 30-minute Intervals) and check it with `ccsim validate` in a test.
- [ ] T073 [P] Update `README.md` with build and run instructions and current status. Do not stage `.odt` files.
- [ ] T074 Review for constitution compliance: section-heading comments in files longer than about 150 lines, no dead code, comments explain why, no suppressed Checkstyle or SpotBugs findings, no stack traces in user-facing output, every user-facing error states what to do next.
- [ ] T075 Run `./gradlew build` and `./gradlew statisticalTest`; confirm that both pass and do a traceability check: every FR-001 to FR-024 and SC-001 to SC-010 maps to at least one automated test, and no earlier-passing requirement test was removed or weakened (constitution II, Coverage). Run `./gradlew traceabilityReport -PstrictCoverage` (fails on any requirement without a test or an entry in `traceability-exemptions.txt`) and review `build/reports/traceability.md` for tests whose English description does not match the requirements they claim; record the generated matrix at the end of `specs/001-core-simulation-engine/quickstart.md`.

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: none. Start immediately.
- **Foundational (Phase 2)**: depends on Setup. Blocks all stories.
- **US1 (Phase 3)**: depends on Foundational. Provides the engine skeleton the other stories refine.
- **US2 (Phase 4)**: depends on US1 (needs a running engine to compare runs).
- **US3 (Phase 5)** and **US4 (Phase 6)**: depend on US1. They touch the same files (`ContactCenter.java`, `Staffing.java`, `AgentState.java`), so do them one after the other (US3 then US4) unless two people coordinate. Test files are independent.
- **US5 (Phase 7)**: depends only on Foundational for the validator itself (T061) and on US1 for wiring (T062); it can run in parallel with US2 to US4.
- **US6 (Phase 8)**: depends on US1; its queries are most meaningful after US3 and US4, because Agent state and Queue Length depend on the full rules.
- **Polish (Phase 9)**: after the desired stories.

### Within Each Story

- Tests first, seen to fail for the expected reason, then implementation (deterministic logic); statistical tests check theory-derived properties with justified tolerances and never pin particular random values; each defect fix starts with a regression test.
- Records and interfaces before services; services before the runner; runner before the public API and CLI.

### Task-level notes

- T017 needs T013, T015. T029 needs T016, T017, T028. T035 needs T029, T033, T034, T032. T037 needs T035, T036. T038 needs T037.
- T051/T052 (US3) and T056 (US4) edit shared engine files: sequence them.
- T062 needs T061 and T038/T039.

## Parallel Opportunities

- Setup: T003, T004, T005, T006 together after T001 and T002.
- Foundational tests T007 to T011 together; then T012, T013, T014, T015, T016, T019, T020 together (different files).
- US1 tests T022 to T027 together; T028, T030, T031, T036, T039 together.
- US2 tests T040 to T043 together; T045 and T046 together.
- US3 tests T047 to T050 together. US4 tests T053 to T055 together.
- US5 tests T058 to T060 and T063 together. US6 T064 to T067 and T069 together.
- Polish T070 to T073 together.

### Parallel Example: User Story 1 tests

```text
Task: "Unit test test/unit/PoissonCallSourceTest.java"
Task: "Unit test test/unit/ParquetEventWriterTest.java"
Task: "Scenario test test/scenarios/BasicDayTest.java"
Task: "Property test test/property/LifecycleInvariantsTest.java"
Task: "Integration test test/scenarios/EnsembleRunTest.java"
Task: "Integration test test/scenarios/FailureIsolationTest.java"
```

---

## Implementation Strategy

### MVP First (User Story 1 only)

1. Phase 1 Setup, Phase 2 Foundational.
2. Phase 3 US1: Scenario in, Parquet out, coherent lives, failure isolation.
3. **Stop and validate**: run the quickstart steps 1 and 6; open a file in DuckDB.
4. Note that US1 rules are baseline only. Do not rely on the output for planning until US3 and US4 are done.

### Incremental Delivery

1. Foundation, then US1 (MVP).
2. US2 (reproducibility and comparability), since later stories rely on deterministic results to debug.
3. US3 (staffing), then US4 (queueing, ordering, Erlang validation).
4. US5 (validation) and US6 (queries) can follow or run in parallel with US3 and US4.
5. Polish.

Because this is a solo project, work through the phases in order, committing after each task or logical group. Stage files by explicit path.

---

## Notes

- [P] tasks touch different files and have no dependency on incomplete tasks.
- The domain model governs: where this task list and `docs/domain-model.md` disagree, the domain model is correct.
- Verify each test fails before implementing.
- Avoid: vague tasks, same-file conflicts between parallel tasks, loosening statistical tolerances to make a test pass.
