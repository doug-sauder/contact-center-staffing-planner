# Data Model: Core Simulation Engine

Domain meanings come from `docs/domain-model.md` and are not restated here. This file lists what the engine holds, what it validates, and what it writes. Names follow the domain model's camelCase attribute names in prose; Java code uses the same names as fields and record components; the Parquet columns use snake_case (see the Event History contract).

## 1. Input: Scenario (immutable)

| Entity | Fields | Validation |
|---|---|---|
| **Scenario** | `id`; `timeFrame`; `queue`; `callVolume` (list); `agents` (list) | `id` non-empty. At least the checks below. |
| **TimeFrame** | `scheduledOpening` (date-time, no zone); `intervalLength` (minutes, > 0); `intervalCount` (integer, > 0) | `scheduledClosing = scheduledOpening + intervalCount × intervalLength`. *intervalLength* is a whole number of seconds. |
| **Queue** | `identity`; `capacity` (integer ≥ 0 or `null` for unlimited); `patienceDistribution`; `alertTimeDistribution`; `complexityDistribution`; `wrapUpTimeDistribution` | One Queue only (domain model 11). |
| **Distribution** | `family` (`constant`, `exponential`, `lognormal`, `unlimited`) and its values | constant: value ≥ 0. exponential: mean > 0. lognormal: mean > 0 and standard deviation ≥ 0. unlimited: *patience* only. All values finite (8.5 Note 3). |
| **callVolume** | list of non-negative numbers | length equals *intervalCount* (8.2). |
| **Agent** | `identity` (unique); `skill` (> 0); `queues` (the Queue's identity); `scheduledShiftStart`; `scheduledShiftEnd`; `breaks` | See rules below. |
| **Break** | `scheduledStart`; `duration` (> 0); `earlyStartAllowance` (≥ 0) | See rules below. |

**Validation rules** (all run before the first Replication; every violation is reported, each naming its rule):

1. **8.1**: *intervalLength* and *intervalCount* positive.
2. **8.2**: *callVolume* has *intervalCount* non-negative values.
3. **8.4, 8.6**: *capacity* is a non-negative integer or unlimited; each distribution has a supported family and allowed values; *unlimited* appears only for *patience*.
4. **8.5**: *identity* values unique; *skill* > 0; every Agent's *queues* names the Scenario's Queue; *scheduledShiftStart* ≥ *scheduledOpening*; *scheduledShiftEnd* > *scheduledShiftStart* and ≤ *scheduledClosing*.
5. **8.5 Note 2**: each break lies within the shift (start and start + duration); breaks do not overlap; *scheduledStart* − *earlyStartAllowance* ≥ *scheduledShiftStart*.
6. **8.5 Note 3 (termination)**: if *patienceDistribution* can give unlimited *patience*, at least one Agent has *scheduledShiftEnd* = *scheduledClosing*.
7. Scheduled times lie on whole microseconds.

Execution settings (not part of the Scenario, 8.7): **ExecutionSettings** = `replications` (integer ≥ 1), `baseSeed` (integer ≥ 0).

## 2. Run-time state (per Replication, discarded at the end)

These implement domain model Section 5 and `docs/implementation-decisions.md`. Nothing here is persisted except through Events.

**Call**: `identity` (arrival index, 1-based), `callerIdentity`, `queue`, `agent` (set at routing), `state` (*Initial*, *Queued*, *Alerting*, *Connected*, *Released*, *Blocked*), `disposition`, the four sampled attributes (*patience*, *complexity*, *prescribedAlertTime*, *requiredWrapUpTime*), `requiredTalkTime` (set at routing), and `abandonToken` (the cancellation handle for the pending abandonment).

**Agent**: `identity`, `skill`, `queues`, `sessionState` (*Logged Out*, *Logged In*), `activityState` (*Inactive*, *Ready*, *Not Ready*, *Alerting*, *Busy*, *Wrap-up*), `readySince` (for longest-idle selection), `notReadyPending` (IMPL-001), `logoutPending` (IMPL-002), `currentCall`, `breakState` (none, pending, in progress; with the break's actual start and its end token), `waitingBreaks` (breaks that became due while another was pending or in progress, IMPL-008).

**Queue**: `calls` (FIFO of *Queued* Calls), `agents` (roster). Membership changes update both sides (IMPL-006) in a single function so they cannot disagree.

**Scheduler entry**: `(time, class, tiebreak, insertionOrder)`, a payload, and a `cancelled` flag. `time` is a `long` of microseconds.

**State transitions** are exactly those of domain model 5.1.3.3 and 5.2.1.3. The engine rejects an impossible transition (a defect) by raising an internal error, which fails that Replication and is reported (R-8); it never records an Event for it.

### Ordering classes (ORD-2)

| Class | Entries |
|---|---|
| 1 | Caller Released Call at the end of Talk Time |
| 2 | Agent Answered Call |
| 3 | Agent Completed Wrap-Up |
| 4 | Staffing, sub-ranked: Agent Became Ready (break end), Agent Logged In and Agent Joined Queue, break due (Agent Became Not Ready or Agent Requested Not Ready), Shift Ended and release |
| 5 | Settle step: pair waiting Calls with available Agents (ORD-3) |
| 6 | Caller Released Call by abandonment |
| 7 | CC Received Call and its result (routed, queued, or blocked) |

Tie-break within a class: Agent identity (Agent entries) or Call arrival index (Call entries) (ORD-4).

## 3. Output: Event History

One table per Replication. Full column list, types and per-Event-type population are in [contracts/event-history-schema.md](contracts/event-history-schema.md). In summary:

- **Always present**: `seq` (unique, increasing), `time`, `event`.
- **Entity columns** (nullable): `actor_type`, `actor_id`, `call_id`, `caller_id`, `agent_id`, `queue_id`.
- **Call attribute columns** (nullable): `patience_s`, `complexity_s`, `prescribed_alert_time_s`, `required_wrap_up_time_s` on CC Received Call; `required_talk_time_s` on CC Routed Call.
- **File metadata**: Scenario JSON, `scenario_id`, `replication_index`, `seed`, `base_seed`, `schema_version`, `engine_version`.

The table is sufficient for every Baseline Metric (FR-019): Call dispositions and Wait Time come from the Call Events; Queue Length from CC Queued Call, CC Routed Call and abandonment Events; Agent state durations from the Agent Events plus the Call Events that put an Agent into *Alerting*, *Busy* and *Wrap-up*. Sample queries in the quickstart check this against DuckDB.

## 4. Run report (returned by the engine, not stored in the Event History)

| Field | Meaning |
|---|---|
| `scenario_id`, `base_seed`, `requested`, `succeeded`, `failed` | Ensemble totals |
| `replications[]` | `index`, `seed`, `status` (`ok` or `failed`), `path` (when ok), `event_count`, `error` (when failed: rule or reason, and what to do next), `duration_s` |

The run report is a return value and an optional `run-report.json` beside the files. It is not an Event History and carries no metrics.

## 5. Relationships

- Scenario 1 — 1..* Replication (via Ensemble settings). A Replication has exactly one Event History file.
- Event History 1 — * Event rows; each row references up to one Call, one Caller, one Agent and one Queue by identity.
- Call * — 1 Queue; Call 0..1 — 1 Agent (set at routing).
- Agent * — 1 Queue (one Queue in the first product).
