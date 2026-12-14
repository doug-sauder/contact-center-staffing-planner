# Contract: Event History file (schema version 0)

One Parquet file per Replication, named `rep-NNNNN.parquet`. The file holds one table, ordered by `seq`, with one row per Event. Meanings of Events and attributes are in `docs/domain-model.md` Section 4 and Section 5.

## Columns

| Column | Type | Null when | Meaning |
|---|---|---|---|
| `seq` | INT64 | never | Sequence number: unique in the Replication, starting at 1, increasing in processing order (ORD-1). Authoritative for the order of Events at the same instant (`offset_us` is equal for such Events). |
| `offset_us` | INT64 | never | Simulation Time of the Event as microseconds since *scheduledOpening*. Use it for ordering by time and for durations. |
| `time_of_day` | TIME (microseconds, no zone, not UTC-adjusted) | never | Simulation Time of the Event as a local time of day: `(scheduledOpening + offset_us) mod 24 h`. Use it for queries such as 08:00 to 09:00. It wraps at midnight in an overnight Day, so do not order by it. A Day is at most 24 hours, so it is unique from opening to closing; Events in the drain after closing can repeat earlier times of day, so filter on `offset_us` when that matters. |
| `event` | STRING (dictionary-encoded) | never | The Event name exactly as in the domain model catalog, for example `CC Received Call`. |
| `actor_type` | STRING | never | `Caller`, `Contact Center`, or `Agent`. |
| `actor_id` | STRING | never | Identity of the Actor. The Contact Center's identity is the constant `cc`. |
| `call_id` | STRING | the Event has no Call object | Call identity. |
| `caller_id` | STRING | the Event is not a Caller or Call-receipt Event | Caller identity, on CC Received Call and Caller Released Call. |
| `agent_id` | STRING | the Event involves no Agent | The Actor on Agent Events; the selected or handling Agent on CC Routed Call and Caller Released Call. |
| `queue_id` | STRING | the Event involves no Queue | Queue identity. |
| `patience_s` | DOUBLE | not CC Received Call | The Caller's *patience* in seconds. `+Infinity` means unlimited. |
| `complexity_s` | DOUBLE | not CC Received Call | The Call's *complexity*, in seconds at skill 1.0. |
| `prescribed_alert_time_s` | DOUBLE | not CC Received Call | *prescribedAlertTime* in seconds. |
| `required_wrap_up_time_s` | DOUBLE | not CC Received Call | *requiredWrapUpTime* in seconds. |
| `required_talk_time_s` | DOUBLE | not CC Routed Call | *requiredTalkTime* in seconds (*complexity* divided by the selected Agent's *skill*). |

Durations are exact multiples of one microsecond, written as seconds. Unlimited *patience* is `+Infinity`, not null, so that "not recorded" and "never abandons" stay distinct.

## Population by Event

| Event | actor_type | call_id | caller_id | agent_id | queue_id | Call attributes |
|---|---|---|---|---|---|---|
| CC Received Call | Contact Center | yes | yes | no | yes | the four sampled attributes |
| CC Queued Call | Contact Center | yes | no | no | yes | no |
| CC Routed Call | Contact Center | yes | no | selected Agent | yes | `required_talk_time_s` |
| CC Blocked Call | Contact Center | yes | no | no | yes | no |
| Agent Logged In | Agent | no | no | Actor | no | no |
| Agent Joined Queue | Agent | no | no | Actor | yes | no |
| Agent Answered Call | Agent | yes | no | Actor | no | no |
| Caller Released Call | Caller | yes | yes | handling Agent, if any | no | no |
| Agent Completed Wrap-Up | Agent | yes | no | Actor | no | no |
| Agent Requested Not Ready | Agent | no | no | Actor | no | no |
| Agent Became Not Ready | Agent | no | no | Actor | no | no |
| Agent Became Ready | Agent | no | no | Actor | no | no |
| Agent Left Queue | Agent | no | no | Actor | yes | no |
| Shift Ended | Agent | no | no | Actor | no | no |
| Agent Logged Out | Agent | no | no | Actor | no | no |

For Caller Released Call, `agent_id` null together with an earlier CC Blocked Call or abandonment tells a query how the Call ended; the Call's disposition is derived from the Event sequence per domain model 5.2.1.3, not stored.

## File metadata (Parquet key-value)

| Key | Value |
|---|---|
| `ccsim.schema_version` | Non-negative integer. Currently `0` (see Versioning). |
| `ccsim.engine_version` | Engine version string. The only metadata that may differ between two runs with the same Scenario and seed. |
| `ccsim.scenario_id` | Scenario `id` |
| `ccsim.scenario` | The full Scenario as JSON (canonical key order) |
| `ccsim.base_seed` | Base seed of the Ensemble |
| `ccsim.replication_index` | Replication index, from 0 |
| `ccsim.seed` | Replication seed (decimal string) |

## Versioning

`ccsim.schema_version` is a single non-negative integer, not a semantic version.

- **Version 0 (development).** The format may change at any time without a version bump and without a migration path. Files with version 0 are disposable: regenerate them from the Scenario and seed. Readers may refuse version 0 files written by a different engine version.
- **Version 1 and later (stable).** The version moves from 0 to 1 when the first release of the simulation engine is finalized. After that, any change to column names, types, meanings or the Event catalog increments the integer. A new column added at the end with no change to existing meanings is still a new version, so a reader can tell which fields to expect.

Readers must check the version and reject values they do not know.
