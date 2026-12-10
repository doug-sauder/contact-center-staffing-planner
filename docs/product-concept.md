# Product Concept: Contact Center Staffing Planner

**Status:** Draft for review. Items marked **[Decide]** are open and need your decision.

This document says what the product is for, who uses it, and how the work is divided into features. It sits above the domain model ([domain-model.md](domain-model.md)), which defines what is simulated and what each metric means, and above the Spec Kit feature specs under [specs/](../specs/), which define one feature each. Terms in capitals (Scenario, Replication, Ensemble, Event History, Service Level, and so on) have the meanings given in the domain model.

## 1. Purpose

A workforce management (WFM) planner needs to know whether a proposed staffing configuration will meet a Service Level Target. Closed-form formulas (Erlang B, C, and A) answer that only for idealized contact centers. This product simulates the contact center day by day, with real Agent schedules, breaks, and Caller behavior, and reports what happens.

The product has three goals:

1. **Answer staffing questions.** "Is this configuration sufficient to achieve the Service Level Target?", "What is the Abandonment Rate at this staffing level?", "How does Service Level vary across the day?"
2. **Be a planning tool used through an API.** Other software, such as a WFM system, submits Scenarios and receives results. A person may also use it directly.
3. **Keep the raw output queryable.** Simulation output is stored so that clients can define their own metrics and run ad hoc queries. Frequently used, standardized metrics may be optimized.

## 2. Users

| User | What they do |
|---|---|
| **WFM planner** | Builds Scenarios (schedules, breaks, forecast Call Volume), runs them, and reads reports to decide whether a schedule is good enough. |
| **Analyst** | Defines custom metrics and queries stored output without rerunning the simulation. |
| **Integrating software** | Calls the API to submit Scenarios, retrieve metrics, and (later) request recommendations. |

## 3. Principles

- **The Event History is the single source of truth.** The engine writes each Replication's Event History and nothing else. Every metric is computed from the Scenario, the Event History, and the measurement settings (domain model 9.1). This is what makes custom and ad hoc metrics possible.
- **Scenarios are complete and self-contained.** A Scenario plus a seed fully determines a Replication. This lets another program define and submit Scenarios and lets any Replication be reproduced.
- **Comparable by construction.** Scenarios that differ only in staffing see the same Calls (domain model 3.3), so differences in results come from the staffing change, not from sampling noise.
- **The simulator reports; it does not recommend.** Choosing Scenarios to meet a target is the planner's job (feature 003 below), built on top of the simulator.
- **Layered, with stable interfaces between layers.** Each layer depends only on the output of the layer below it.

## 4. Layers and features

```
 003 Staffing planner      recommends schedules and staffing to meet a target
          │ uses
 002 Metrics and reporting  computes metrics and summaries, produces reports
          │ reads
 001 Simulation engine      runs Scenarios, writes Event Histories
```

The interface between 001 and 002 is the stored Event History together with its Scenario (spec 001, FR-019 to FR-021). The interface between 002 and 003 is the metrics API.

### 4.1. Feature 001: Core simulation engine (specified)

Spec: [specs/001-core-simulation-engine/spec.md](../specs/001-core-simulation-engine/spec.md).

Takes a valid Scenario and a number of Replications, runs them, and writes one durable, queryable Event History per Replication. It does not compute metrics (FR-017). It is invocable programmatically (FR-023).

Not useful to an end user on its own. It is the foundation the other features depend on.

Decisions:

- **[Decided]** The Event History is stored as one columnar file (Parquet) per Replication, with the Scenario, seed, and a schema version in the file metadata. The engine maintains no database. Reasons: the Event History is append-only and metrics are aggregations over a few columns, which columnar storage handles best; Replications are independent, so parallel runs do not contend over a shared store; and embedded engines such as DuckDB can query the files directly, which supports ad hoc and custom metrics. JSON is an optional export, not the stored form. A catalog (which Scenario, Ensemble, and Replication each file belongs to, plus cached standard metrics) belongs in 002 and is rebuilt from the files if lost.

Open details for the 001 spec: how to lay out Events that record different fields (one wide table with nullable columns, or a table per Event type), and whether to write at the end of each Replication or in row groups as it runs. Settle both with the sample queries in section 7 before building 001.

### 4.2. Feature 002: Metrics and reporting (not yet specified)

Turns stored Event Histories into answers a planner can use.

Scope (proposed):

- **Baseline Metrics** (domain model 9.3): Call Volume, Service Level, Average Speed of Answer, Abandonment Rate, Block Rate, Average Handle Time, Occupancy, Utilization, Queue Length, and the others defined there. Measured per Interval and per Day.
- **Ensemble Summaries** (domain model 9.1): the combination of one metric's Measurements across Replications (for example mean and confidence interval), so a single noisy Replication is not mistaken for the answer.
- **Custom Metrics** (domain model 9.4): a client-defined rule over the Scenario, Event History, and Period, with no engine change.
- **Reports**: Service Level against the target across the day, Abandonment Rate by Interval, a staffing-versus-demand view, and side-by-side comparison of two Scenarios.
- **Metrics API**: request a metric or report for a stored Ensemble and receive the result.

Open questions for this feature's spec:

- **[Decide]** What does "report" mean to the first users: an API response (JSON or CSV), a rendered document or page, or a chart in a UI? This decides whether feature 002 includes any presentation layer.
- **[Decide]** Which Baseline Metrics are required for the first release? (This is OQ-22 in the earlier domain model drafts: which simulation-user questions the MVP answers.)
- **[Decide]** Are metrics computed on request, precomputed when an Ensemble completes, or both? The principle that standardized metrics may be optimized suggests both, with on-request as the fallback.
- **[Decide]** What is the query mechanism for ad hoc and custom metrics: SQL over the stored Event History, a metric-definition language, or code supplied by the client?

### 4.3. Feature 003: Staffing planner (not yet specified)

Uses the simulator and the metrics to answer "what staffing do I need?" rather than only "what happens with this staffing?".

Scope (proposed, to be decided later): propose candidate Scenarios (add or move shifts and breaks), run and compare them through 001 and 002, and recommend a configuration that meets the Service Level Target at acceptable cost. The domain model (1.2) already places this outside the simulator.

This feature should not start until 001 and 002 are working, and its scope should be revisited then.

## 5. Cross-cutting concerns not covered by any feature yet

These do not belong to the domain model, and none is yet assigned to a feature spec. Each needs an owner before the first release.

| Concern | Notes |
|---|---|
| **API and interfaces** | The domain model (1.2) excludes APIs and file formats. 001 requires only programmatic invocation. A public API for submitting Scenarios and retrieving results needs a home, probably as part of 002, or a separate feature if it grows. |
| **Scenario authoring** | How a planner creates a Scenario (file, form, import from a WFM system). Out of scope for 001. |
| **Storage and retention** | 001 requires durable, queryable storage (FR-021). Retention, size, and cost for large Ensembles are not addressed. Format and database decided in 4.1 (Parquet files, no engine database); retention is open. |
| **Authentication and multi-user use** | Not addressed. Relevant once the API is exposed. |
| **Forecast input** | Call Volume per Interval is an input. Producing it from history is out of scope. |

## 6. Suggested sequence

1. **Finish and build 001.** Before building, check that the storage format chosen for the Event History is adequate for 002's queries (see section 7).
2. **Specify 002** once the first Event Histories exist, so its spec rests on real data. Answer the four **[Decide]** questions in 4.2 first (the storage format is decided in 4.1).
3. **Revisit 003** after 002 delivers reports a planner actually uses.

## 7. Risks

- **Storage fit.** If the Event History format makes common queries slow or awkward, 002 is expensive to build. Mitigation: before 001 is done, write a few real metric queries (Service Level per Interval, Queue Length over time) against a sample Event History, in the chosen format (see 4.1).
- **Format lock-in.** Changing the Event History format after Event Histories exist forces a migration. Mitigation: store a schema version with every file, and keep the format decision (4.1) separate from the query mechanism (4.2) so either can change.
- **Metric definitions drift.** If 002 defines a metric differently from domain model 9.3, results will disagree with the Erlang validation (domain model 10). Mitigation: the domain model governs; 002 cites metric definitions rather than restating them.
- **Scope creep into 001.** Pressure to add "just one metric" to the engine undermines the Event-History-only design (FR-017). Mitigation: keep metrics in 002.
- **API shape set too early.** FR-023 requires only programmatic invocation. A public API designed before 002 exists may need rework.
