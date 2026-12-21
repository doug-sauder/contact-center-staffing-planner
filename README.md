# Contact Center Staffing Planner

A workforce-management (WFM) tool that helps answer a core contact center question: *how
many Agents do we need, and when, to hit our service goals?*

It does this by simulating an inbound voice contact center. Given a staffing schedule
and expected call volume, the simulator reports what customers and Agents would
experience: Service Level, ASA (Average Speed of Answer), abandonment, Queue length,
Occupancy, and more.

## Why

Spreadsheet staffing formulas such as Erlang C assume steady-state behavior and ignore
real-world effects like abandonment, wrap-up, breaks, and shift ends. Simulation handles
these naturally. It also shows the *spread* of outcomes, not only an average, because
each Scenario runs many times with different random values.

## Approach

- **Discrete-event simulation (Monte Carlo).** A Scenario defines the call arrivals,
  Queue settings, and Agent schedules. The simulator runs it as an Ensemble of
  independent Replications.
- **Event History as the only output.** Each Replication records every Event (call
  received, queued, routed, answered, abandoned, and so on). All metrics are computed
  afterward from that record, so you can define a new metric later without re-running
  the simulation.
- **API-first.** The planner is intended to be driven through an API, with results
  stored in a form that supports client-defined and ad hoc queries.
- **Compare staffing options.** An Experiment runs several Scenarios side by side, such
  as 38 to 46 Agents in steps of 2.

## Status

MVP (minimum viable product) is in progress.

The domain model document is written and approved. This document defines the entities,
events, state machines, and metric definitions that the implementation will follow.

- [Domain model](docs/domain-model.md)

The project uses [Spec-Kit](https://github.com/github/spec-kit) for spec-driven
development. Feature specs, plans, and tasks are derived from the domain model. The
following
[steps](https://github.com/github/spec-kit/blob/main/docs/quickstart.md#recommended-process)
are completed:

1. `speckit-constitution` - Constitution is created with full human review and revision.
2. `speckit-specify` - The specification document
   [spec.md](specs/001-core-simulation-engine/spec.md) generated with full human review
   and revision.
3. `speckit-clarify` - Human/AI conversation to resolve ambiguities. (Most ambiguities
   clarified through the domain model.)
4. `speckit-plan` - Technical decisions that affect implementation. Project will use
   Java 25 and other components of a modern Java toolchain such as Gradle.
5. `speckit-tasks` - [tasks.md](specs/001-core-simulation-engine/tasks.md) generated
   with full human review and revision.
6. `speckit-analyze` - AI-led review and report. Human review of the findings. Final
   changes before coding phase (implementation).

Incremental implementation (`speckit-implement`) in progress.

Current development work is on the `001-core-simulation-engine` feature branch. Spec-Kit
documents live in [specs/001-core-simulation-engine](specs/001-core-simulation-engine)
subdirectory.

## Scope

The MVP (minimum viable product) covers inbound voice calls, one Contact Center, and one
Queue. Other channels and the staffing recommendation logic itself are out of scope for
the initial simulator.

## License

[MIT](LICENSE)
