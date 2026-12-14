# Feature Specification: Core Simulation Engine

**Feature Branch**: `001-core-simulation-engine`

**Created**: 2026-12-03

**Status**: Draft

**Input**: User description: "Build the core simulation engine: given a Scenario (Parameters, Staffing Policy, Agent schedules), run Replications and write each Replication's Event History as the only output, so that metrics can be computed later by query. Domain semantics are defined in docs/domain-model.md; implementation constraints are in docs/implementation-decisions.md."

Terms in capitals (Scenario, Replication, Event History, Queue, Agent, Call, and so on) have the meanings given in `docs/domain-model.md` (the "domain model"). Rule IDs (STF-n, ORD-n, SIM-n, AGT-n) refer to that document. The domain model governs: where this spec and the domain model disagree, the domain model is correct.

## Clarifications

### Session 2026-12-10

- Q: Should the Event History be one table or one table per Event type? → A: One table, one row per Event, with a nullable column for each field that applies to only some Event types.
- Q: If one Replication fails partway, should the engine stop the Ensemble or continue? → A: Continue running the remaining Replications and report which failed and why.

## User Scenarios & Testing

### User Story 1 - Run an Ensemble and obtain Event Histories (Priority: P1)

A client (a planner, an analyst, or the future staffing planner) submits a Scenario and asks for a number of Replications. The engine runs each Replication from the opening to the end of the drain after closing, and records every Event that occurred, with the Simulation Time, Actors, and Objects involved. The Event History is the engine's only output. The client computes any metric afterwards by querying it.

**Why this priority**: This is the engine's reason to exist. Without a complete, correct Event History nothing downstream (metrics, summaries, staffing recommendations) can work.

**Independent Test**: Submit a small Scenario (one Queue, a few Agents with shifts and a break, a modest Call Volume) for several Replications. Confirm that each Replication yields one Event History, that every Call has a coherent life (received, then exactly one of blocked, abandoned, or answered-and-completed), and that every Agent has a coherent shift (logged in, joined, … left, logged out).

**Acceptance Scenarios**:

1. **Given** a valid Scenario and a request for N Replications, **When** the engine runs, **Then** it produces N Event Histories, each identified by the Scenario, the Replication index, and the Replication's seed.
2. **Given** a completed Replication, **When** the Event History is examined, **Then** each Event carries its type, Simulation Time (as an offset from opening and as a time of day), a sequence number unique within the Replication, and the Entities it involved (ORD-1).
3. **Given** a completed Replication, **When** the Event History is examined, **Then** every Call that arrived has exactly one final outcome (*Blocked*, *Abandoned*, or *Completed*), and every Agent who logged in has logged out.
4. **Given** a Scenario with Calls still waiting at *scheduledClosing*, **When** the Replication runs, **Then** it continues past closing until all waiting Calls are resolved and all Agents are released (STF-8, STF-9).
5. **Given** a completed Replication, **When** the Event History is examined, **Then** each Event also carries the information that the Event catalog (domain model Section 4) lists for its type. For example, CC Received Call records the destination Queue and the Call's *patience*, *complexity*, *prescribedAlertTime*, and *requiredWrapUpTime*, and CC Routed Call records the selected Agent and the Call's *requiredTalkTime*.

---

### User Story 2 - Reproduce and compare Replications (Priority: P1)

A planner reruns the same Scenario with the same seed and expects an identical Event History. A planner comparing two Agent schedules for the same day expects the same Calls to arrive at the same times in both, and each Call to be equally patient and equally complex, so that differences in results result only from the staffing change.

**Why this priority**: Repeatability (SIM-1), comparability (SIM-2), and same Calls (SIM-3) are what make the simulator trustworthy for comparing Scenarios. They are model rules, not optional features.

**Independent Test**: Run a Scenario twice with the same seed and compare Event Histories for equality. Run two Scenarios that differ only in Agent schedules (or Queue settings or distributions other than demand) with the same seed and compare the Call arrival times and each Call's *patience*, *complexity*, *prescribedAlertTime*, and *requiredWrapUpTime*.

**Acceptance Scenarios**:

1. **Given** a Scenario and a seed, **When** it is run twice, **Then** the two Event Histories are identical, including sequence numbers (SIM-1).
2. **Given** two Scenarios with the same time frame and *callVolume* but different Agent schedules, Queue settings, or distributions, **When** each is run with the same seed, **Then** every Call arrives at the same Simulation Time in both (SIM-2).
3. **Given** an Ensemble with a base seed, **When** any single Replication is rerun on its own using its index, **Then** it reproduces the same Event History it produced within the Ensemble.
4. **Given** two Replications of one Ensemble, **When** their Event Histories are compared, **Then** they differ (each Replication has a different seed).
5. **Given** two Scenarios with the same time frame, *callVolume*, and distributions but different Agent schedules, Agent *skill* values, or Queue *capacity*, **When** each is run with the same seed, **Then** the Call in each arrival position has the same *patience*, *complexity*, *prescribedAlertTime*, and *requiredWrapUpTime* in both (SIM-3).
6. **Given** the two Scenarios of the previous scenario, **When** a Call is answered by Agents of different *skill* in the two runs, **Then** its *requiredTalkTime* differs only through the *skill* values: *requiredTalkTime* equals *complexity* divided by *skill* in each.

---

### User Story 3 - Agents follow the Staffing Policy (Priority: P1)

A planner supplies Agent schedules (shift start and end, Queues to join, breaks with start, duration, and early-start allowance). The engine has Agents log in, join Queues, take breaks, finish Calls in hand, leave Queues, and log out, as defined by the Staffing Policy (domain model 6.2), including the closing and drain behavior.

**Why this priority**: Staffing is the variable a planner changes between Scenarios. If Agent behavior deviates from the Staffing Policy, every comparison is wrong.

**Independent Test**: Run focused Scenarios, one per rule (STF-1 to STF-10), and check the Event History against the rule: for example, an Agent on a Call when a break falls due starts the break after Wrap-up; an Agent whose shift ends at closing stays until no Calls are waiting.

**Acceptance Scenarios**:

1. **Given** a *Ready* Agent when a break becomes due, **When** the break becomes due, **Then** the Agent becomes *Not Ready* at once and becomes *Ready* again after the break's full duration (STF-1, STF-3).
2. **Given** an Agent *Busy* when a break becomes due, **When** Wrap-up ends, **Then** the Agent goes *Not Ready* rather than taking a waiting Call (STF-2).
3. **Given** two breaks that become due back to back, **When** the first ends, **Then** the second starts at once with no Agent Became Ready between them (STF-4).
4. **Given** a break that has not started when the shift ends, **When** the shift ends, **Then** the break is not taken and leaves no Event (STF-5, ORD-6).
5. **Given** an Agent on a Call when the shift ends before closing, **When** the Call and Wrap-up finish, **Then** the Agent has left the Queue at the shift end, receives no new Calls, and logs out after Wrap-up (STF-6, STF-7).
6. **Given** an Agent whose shift ends at closing, **When** Calls are still waiting, **Then** the Agent stays joined and keeps taking Calls until no Calls are waiting, and is then released (STF-8, STF-9).

---

### User Story 4 - Calls follow the Queueing Policy and Event Ordering (Priority: P1)

Calls arrive as a Poisson process whose rate is constant within each Interval. Each Call is routed, queued, or blocked per the Queueing Policy; queued Callers may abandon when their patience runs out; answered Calls go through alerting, talk, and wrap-up, where the Call's *requiredTalkTime* is its *complexity* divided by the answering Agent's *skill*. Events at the same instant are processed in the order the domain model fixes (Section 7), so the Event History is unambiguous.

**Why this priority**: The Call lifecycle and the fixed processing order determine every Call-based metric (Service Level, ASA, abandonment, blocking).

**Independent Test**: Run Scenarios whose results can be checked by hand (capacity zero, no Agents, unlimited patience with a closing Agent, constant distributions) and assert the exact Events. Compare statistical output against the Erlang B, C, and A reference behavior described in domain model Section 10.

**Acceptance Scenarios**:

1. **Given** a Queue with *capacity* zero and no available Agent, **When** a Call arrives, **Then** it is blocked on arrival and never queued.
2. **Given** an available Agent and a Call arriving, **When** the Call is received, **Then** it is routed at once to the Agent who has been *Ready* longest, with ties broken by lower Agent identity (ORD-4).
3. **Given** several waiting Calls and an Agent entering *Ready*, **When** routing occurs, **Then** the Call with the earliest arrival is routed (FIFO).
4. **Given** the Events pending at one instant include a queued Call's patience expiry and an Agent becoming available, **When** the instant is processed, **Then** the Call is routed rather than abandoned (ORD-2, ORD-3). Because Call arrival times are random, a full Replication cannot be made to produce this coincidence; it is verified by presenting the coincident Events to the event-ordering logic directly (see Assumptions).
5. **Given** the Events pending at one instant include a Call arrival and an Agent's shift start, **When** the instant is processed, **Then** the Agent is available to the Call (ORD-5). As with scenario 4, this is verified at the event-ordering level, not through random arrivals.
6. **Given** an Erlang C, B, or A matching Scenario (every Agent at *skill* 1.0) run for enough Replications, **When** the Event Histories are queried, **Then** the Wait Time, blocking probability, and abandonment rate agree with the formulas within statistical tolerance.
7. **Given** a Call with *complexity* c routed to an Agent with *skill* s, **When** the Call is answered, **Then** its *requiredTalkTime* is c / s, and its *prescribedAlertTime* and *requiredWrapUpTime* are unaffected by s.

---

### User Story 5 - Reject invalid Scenarios before running (Priority: P2)

A client submits a Scenario that violates a rule of the domain model (for example, unlimited patience with no Agent who stays until closing, a break outside the shift, or a shift ending after closing). The engine rejects it before the first Replication runs and says which rule is violated.

**Why this priority**: A bad Scenario could run forever or give meaningless results. Early, specific rejection protects the client, but the engine delivers value on valid input without it.

**Independent Test**: Submit one invalid Scenario per validation rule and confirm each is rejected with a message naming the problem, and that no Event History is produced.

**Acceptance Scenarios**:

1. **Given** a Queue whose patience can be unlimited and no Agent joined to it with *scheduledShiftEnd* equal to *scheduledClosing*, **When** the Scenario is submitted, **Then** it is rejected before any Replication runs (termination rule, 8.5 Note 3).
2. **Given** a break that overlaps another break, lies outside the shift, or starts early before the shift start, **When** the Scenario is submitted, **Then** it is rejected.
3. **Given** a distribution with a negative or unsupported family or values, or a *callVolume* list whose length is not *intervalCount*, or an Agent *skill* that is not greater than zero, **When** the Scenario is submitted, **Then** it is rejected.

---

### User Story 6 - Query the Event History for ad hoc metrics (Priority: P2)

An analyst or client who defines their own metrics reads the stored Event History and computes metrics from it without rerunning the simulation. The engine does not compute metrics itself.

**Why this priority**: This is the point of making the Event History the only output. It follows from US1 once the output is stored in a form that can be queried, but metric computation itself is a separate, later feature.

**Independent Test**: From a stored Event History and its Scenario alone, compute the baseline Call-based and time-based metrics of domain model Section 9 using ordinary queries, with no information from the engine other than the Event History and Scenario.

**Acceptance Scenarios**:

1. **Given** a stored Event History and its Scenario, **When** a client queries for Call outcomes per Interval, **Then** Call Volume, answered, abandoned, and blocked counts can be determined from the Events alone.
2. **Given** a stored Event History, **When** a client queries for the number of Calls waiting over time, **Then** the Queue Length at any Simulation Time can be reconstructed.
3. **Given** a stored Event History, **When** a client queries for Agent state over time, **Then** the time each Agent spent *Ready*, *Alerting*, *Busy*, in *Wrap-up*, *Not Ready*, and *Inactive* can be reconstructed.
4. **Given** a stored Event History, **When** a client groups Calls by *complexity*, *patience*, or the Agent who answered, **Then** metrics such as AHT by *complexity* band can be computed from the recorded Event data and the Scenario alone.
5. **Given** the same Event History queried at a later date, **When** a different metric definition is applied, **Then** it can be computed without rerunning the Replication.

---

### Edge Cases

- A Scenario with no Agents: every Call is blocked (capacity zero) or queued until abandonment; with unlimited patience it is invalid.
- A Scenario with zero *callVolume* in every Interval: Event History contains only Agent Events.
- *callVolume* of zero in some Intervals and large in others: arrival rate changes exactly at Interval boundaries.
- An Agent whose shift starts and ends at the same instants as other Agents' events: processed by Agent identity (ORD-4).
- An Agent whose Agent Joined Queue and break due time coincide never becomes available and receives no Call in between (ORD-3).
- An Agent's Wrap-up ends at the instant a break becomes due: the Agent goes on the break and does not take a waiting Call.
- Zero-length alerting, talk, or wrap-up (zero *prescribedAlertTime*, *complexity*, or *requiredWrapUpTime*): Events share an instant and are ordered by class and sequence number.
- A Call that is blocked, or routed on arrival, never uses its *patience*, but its *patience* and other sampled attributes are still set when it arrives and are recorded (SIM-3).
- An Agent with *skill* other than 1.0: the Call's *requiredTalkTime* is *complexity* divided by *skill*; *prescribedAlertTime* and *requiredWrapUpTime* are unchanged.
- An Agent released while *Alerting*, *Busy*, or in *Wrap-up*: leaves the Queue at once, finishes the Call, goes *Inactive* at end of Wrap-up, then logs out.
- A break in progress when the shift ends before closing is cut short; its end Event is cancelled and leaves no trace (ORD-6).
- A shift ending at closing while a break runs: the break runs to its end unless the Queue becomes empty first, in which case the Agent is released and the break cut short.
- The Replication continues past *scheduledClosing* to drain waiting Calls; the last Event may fall well after closing.
- A Call arriving exactly at *scheduledClosing* is not an arrival (ORD-5). With random arrivals this has probability zero in a full Replication; the boundary is verified at the arrival-generation level.
- A Replication requested with a seed or index that was already used: the result is identical (SIM-1), not an error.
- A large Ensemble of long days: output must be written per Replication so one failing or interrupted Replication does not lose completed Replications.

## Requirements

### Functional Requirements

**Input and validation**

- **FR-001**: The engine MUST accept a Scenario containing every Parameter in domain model Section 8 (time frame, demand, caller behavior, Queue settings, Agent schedules and *skill*, distributions) and MUST NOT depend on any hidden default.
- **FR-002**: The engine MUST accept execution settings separately from the Scenario: the number of Replications and a base seed.
- **FR-003**: The engine MUST validate the Scenario before running any Replication and MUST reject an invalid Scenario with a message that identifies the violated rule. Validation MUST include the termination rule (8.5 Note 3), shift and break placement and non-overlap (8.5 Notes 1 and 2), *callVolume* length equal to *intervalCount*, a positive *skill* for every Agent (8.5), and supported distribution families with allowed values (8.6).
- **FR-004**: The engine MUST support the distribution families Constant, Exponential, and Lognormal (specified by mean and standard deviation), and Unlimited for *patience* only.

**Running Replications**

- **FR-005**: The engine MUST run the requested number of Replications of one Scenario, each with its own seed derived from the base seed and the Replication index, so that any Replication can be rerun on its own.
- **FR-006**: The engine MUST produce the same Event History when the same Scenario is run with the same seed (SIM-1).
- **FR-007**: The engine MUST produce the same Call arrival times for Scenarios that share the same time frame and *callVolume*, when run with the same seed, whatever their other Parameters (SIM-2).
- **FR-024**: The engine MUST give each Call the same *patience*, *complexity*, *prescribedAlertTime*, and *requiredWrapUpTime* in any two Replications that have the same seed and whose Scenarios have the same time frame, *callVolume*, and distributions, whatever their Agent schedules, Agent *skill* values, and Queue *capacity* (SIM-3).
- **FR-008**: Replications MUST be independent of one another: the result of one Replication MUST NOT depend on whether or in what order other Replications ran.
- **FR-009**: Each Replication MUST run until all Calls are resolved and all Agents have logged out, including the drain after *scheduledClosing*.

**Model behavior**

- **FR-010**: The engine MUST generate Call arrivals as a Poisson process with a rate of *callVolume*[i] / *intervalLength* in Interval i, with arrivals only in the half-open window from *scheduledOpening* to *scheduledClosing* (ORD-5).
- **FR-011**: The engine MUST implement the Call lifecycle, Agent lifecycle, and Queue behavior of domain model Section 5, including the states and transitions defined there, and MUST record an Event for every State change.
- **FR-012**: The engine MUST implement the Queueing Policy: routing on arrival, queueing when the Queue is not full, blocking only when the Queue is full, longest-idle Agent selection, and FIFO Call selection (6.1).
- **FR-013**: The engine MUST implement the Staffing Policy: login and joining at shift start; breaks due, started, deferred, queued back-to-back, and ended (STF-1 to STF-5); and shift end and release before and at closing (STF-6 to STF-10).
- **FR-014**: The engine MUST process Events one at a time in the order fixed by Section 7: by class at the same instant, by Agent identity or Call arrival order within a class, with routing deferred until the instant has settled (ORD-1 to ORD-5).
- **FR-015**: The engine MUST NOT record an Event that was cancelled before it took effect (ORD-6), and MUST NOT let a cancelled Event affect any later behavior.
- **FR-016**: The engine MUST sample each Call's *complexity*, *prescribedAlertTime*, and *requiredWrapUpTime*, and the Caller's *patience*, when the Call arrives, from the Queue's *complexityDistribution*, *alertTimeDistribution*, *wrapUpTimeDistribution*, and *patienceDistribution*, independently of each other, for every Call whether or not it is later queued, routed, or answered. When a Call is routed, the engine MUST set its *requiredTalkTime* to its *complexity* divided by the *skill* of the selected Agent. *skill* MUST NOT affect *prescribedAlertTime* or *requiredWrapUpTime*.

**Output**

- **FR-017**: The engine's only output for a Replication MUST be its Event History. It MUST NOT compute or store metrics, summaries, or aggregates.
- **FR-018**: Every Event in the Event History MUST carry its type, the Simulation Time at which it occurred (recorded both as an offset from *scheduledOpening* and as a local time of day, with no date and no zone), a sequence number unique within the Replication and increasing in processing order, its Actor, its Object (if any), the identity of each Entity it involved, and any further information that the Event catalog (domain model Section 4, "Recorded in Event History") lists for its type, including the sampled Call attributes on CC Received Call and the selected Agent and *requiredTalkTime* on CC Routed Call.
- **FR-019**: The Event History MUST contain enough information that every Baseline Metric in domain model Section 9 can be computed from it together with the Scenario and measurement settings, with no information from the engine's internals.
- **FR-020**: Each Event History MUST be identifiable by the Scenario (its *id*), the Replication index, and the Replication's seed, so that it can be matched to its Scenario and rerun.
- **FR-021**: Event Histories MUST be stored durably, one columnar file per Replication, in a form that supports ad hoc querying by Event type, Simulation Time, and Entity, and MUST remain available after the engine has finished. The engine MUST NOT require or maintain a database. The Event History is a single table with one row per Event, ordered by sequence number; fields that apply to only some Event types are nullable columns of that table. The file metadata MUST include the Scenario, the Replication's seed and index, and a schema version.
- **FR-022**: Each Replication's Event History MUST be written as a unit when that Replication completes, so that a failure in one Replication does not lose or corrupt others already completed. A failed Replication MUST NOT leave a partial or misleading file, and MUST NOT stop the remaining Replications: the engine MUST continue with them and report, for each failed Replication, its index, its seed, and the reason.
- **FR-023**: The engine MUST be invocable programmatically, so that other software (such as the staffing planner) can submit a Scenario and execution settings and obtain a reference to the resulting Event Histories.

### Key Entities

- **Scenario**: A complete, identified set of Parameter values (time frame, demand, Queue settings and distributions, Agent schedules and *skill*). Applies unchanged to every Replication in an Ensemble.
- **Execution Settings**: The number of Replications and the base seed. Not part of the Scenario.
- **Ensemble / Replication**: A set of Replications of one Scenario; each Replication has an index and a seed and produces exactly one Event History.
- **Event History**: The ordered record of one Replication, held as one table with one row per Event: type, Simulation Time, sequence number, Actor, Object, and involved Entities, plus nullable columns for type-specific fields. The engine's only output.
- **Event**: A point-in-time occurrence that changes the State of one or more Entities (catalog in domain model Section 4).
- **Call, Caller, Agent, Queue, Contact Center**: The simulated Entities with the attributes, states, and relationships defined in domain model Section 5. Their changes appear in the Event History as Events.
- **Agent Schedule**: An Agent's identity, Queues, shift start and end, and breaks (start, duration, early-start allowance).
- **Call attributes and Agent skill**: A Call has *patience*, *complexity*, *prescribedAlertTime*, and *requiredWrapUpTime*, sampled when it arrives, and a *requiredTalkTime* derived when it is routed. An Agent has a *skill*: a positive number, with 1.0 as the baseline, set by the Scenario (domain model 5.1.3.2, 5.2.1.2).

## Success Criteria

### Measurable Outcomes

- **SC-001**: Running the same Scenario with the same seed twice yields identical Event Histories in 100% of test runs.
- **SC-002**: For pairs of Scenarios that differ only in Agent schedules, Queue settings, or non-demand distributions, the Call arrival times are identical for every Call in 100% of test runs.
- **SC-003**: For every Replication in the verification suite, every Call has exactly one final outcome and every Agent who logged in has logged out; no Call or Agent is left unresolved.
- **SC-004**: Each rule in the domain model that can be demonstrated by a small example (STF-1 to STF-10, ORD-1 to ORD-6, and the Queueing Policy rules) has at least one hand-checkable example whose Event History matches the rule exactly. Rules that depend on Events coinciding with a random Call arrival time (ORD-2, ORD-3, ORD-5) are demonstrated at the event-ordering level, not through a full Replication.
- **SC-005**: In the validation runs of domain model Section 10 (Erlang B, C, and A), the simulated results agree with the formula values in each middle Interval, judged statistically across Replications. For each metric (mean Wait Time, blocking probability, abandonment probability) and each middle Interval, the Replications give one estimate each; these are independent, so the sample mean and its standard error (sample standard deviation divided by the square root of the number of Replications R) give a confidence interval. The standard error is computed across Replications, never across the Calls within one Replication, because those Calls are correlated. The criterion has two parts: (a) the formula value lies within the confidence interval of the simulated mean (Student's t with R − 1 degrees of freedom), at a confidence level set so that the whole validation suite has a false-failure probability of at most 0.001 when the simulator is correct, that is, each of the K comparisons in the suite is tested at significance level 0.001 / K (Bonferroni); and (b) R is large enough that the half-width of that interval is at most 0.01 for a probability and at most 5% of the formula value for mean Wait Time, so that agreement is not due to a wide interval. R is at least 100 and is increased until (b) holds. The validation suite runs with a fixed base seed, so its outcome is reproducible (SIM-1). The response to a failure is described in the Assumptions.
- **SC-006**: All Baseline Metrics of domain model Section 9 can be computed from stored Event Histories, the Scenario, and measurement settings alone, with no rerun and no engine involvement.
- **SC-007**: A Scenario that violates any validation rule is rejected before any Replication runs in 100% of test cases, with a message that names the violated rule.
- **SC-008**: A typical day (one Queue, 100 Agents, 48 half-hour Intervals, about 10,000 Calls) runs 100 Replications to completion in under 10 minutes on an ordinary workstation, so a planner can compare several Scenarios within one working session.
- **SC-009**: A failure in one Replication leaves every other Replication's Event History intact and queryable, whether it completed before or after the failure, and the failed Replication is reported with its index, seed, and reason.
- **SC-010**: For pairs of Replications with the same seed and the same time frame, *callVolume*, and distributions, that differ only in Agent schedules, Agent *skill* values, or Queue *capacity*, every Call has identical *patience*, *complexity*, *prescribedAlertTime*, and *requiredWrapUpTime* in 100% of test runs.

## Assumptions

- The domain model (`docs/domain-model.md`) is the authority for behavior. The implementation decisions (`docs/implementation-decisions.md`) are inputs to design planning, not to this spec, and bind the design only as they carry out domain model rules.
- Scope matches the domain model's initial product: one Queue, inbound voice Calls only, Poisson arrivals only, breaks are the only reason for an Agent to go *Not Ready*, and distributions constant across the day (Section 11).
- The engine records Events and does not compute metrics, summaries, confidence intervals, or Ensemble Summaries; those are separate downstream features (Sections 3.2 and 9).
- Metric calculation, summarization, and the staffing planner are out of scope, as are user interfaces and Experiment management (running and comparing multiple Scenarios). A client can run an Experiment by calling the engine once per Scenario.
- An Agent's *skill* affects only a Call's *requiredTalkTime*, through the Call's *complexity*, and does not change during a Replication. A Call's *patience*, *complexity*, *prescribedAlertTime*, and *requiredWrapUpTime* are independent of each other (Section 11).
- Open Questions in the domain model on *skill* beyond its effect on *requiredTalkTime*, correlated Call attributes, and *skill* by Queue are unresolved. This spec follows Section 11.
- Per-Agent Occupancy and Utilization metrics are not required for this feature (Section 11), but the Event History retains the information to compute them later.
- Execution settings (number of Replications, base seed) are supplied by the client with each request; if no seed is given, the client is told which seed was used so the run can be repeated.
- Demand is always generated randomly; the Scenario has no way to supply Call arrival times, and replay of recorded arrivals is out of scope (a possible later advanced feature). Ties that depend on a random arrival time cannot be produced on demand, so how to exercise them (for example, a test seam on the event-ordering logic or the arrival source, kept outside the Scenario) is a design decision for the planning phase. The domain model is unchanged.
- The storage format is decided in `docs/product-concept.md` 4.1: one Parquet file per Replication, no engine database, and JSON only as an optional export. A catalog of which files belong to which Scenario, Ensemble, and Replication belongs to a later feature (002) and can be rebuilt from the files. The query mechanism is not part of this feature.
- **Response to a failed SC-005 validation.** A failure does not by itself show that the simulator is wrong; with a correct simulator it still occurs with probability at most 0.001 per suite. The response is: (1) reproduce the failure from its seed and record the metric, Interval, direction, and size of the gap in standard errors; (2) rerun with a second, pre-declared base seed and a larger R, without adjusting the significance level or the precision limits (drawing seeds until one passes would defeat the test); (3) treat the failure as a chance outlier only if it does not recur, and as a defect if it recurs on the independent seed, particularly if the gap persists in the same direction across Intervals or metrics. A defect may lie in the simulator, the formula implementation (Erlang A is numerically delicate), or the validation setup, including the warm-up in the middle Intervals and the zero Alert Time and Wrap-up Time conditions of domain model Section 10.
- Simulation Time runs continuously with no daylight-saving adjustment (8.1). A client who needs to model a transition day shifts the *callVolume* curve (for example, so that volume starts to rise at 7:00 or 9:00 instead of 8:00) rather than the clock.
- A 24x7 Contact Center (no closing, no drain) and a warm start (a warm-up period or an initial state) are out of scope (domain model 8.1 and 11). Every Replication starts empty at *scheduledOpening*. A possible later feature.
- A Day is at most 24 hours; a multi-day Day is out of scope. A Day may pass midnight (an overnight Day, such as 22:00 to 06:00). The Scenario carries times of day and no date, so an Ensemble is not tied to a calendar date.
- The performance target in SC-008 is a planning-level expectation, not a contractual limit. The project constitution subordinates performance to correctness and simplicity at this stage.
- Open Question 12 in the domain model (whether breaks need their own start and end Events) is unresolved. This spec follows the Event catalog as it stands. If the catalog changes, FR-018 and FR-019 apply to the new catalog.
