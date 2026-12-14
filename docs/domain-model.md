---
title: Domain Model - Contact Center Simulator
version: 0.2.0
status: baseline            # draft | baseline | approved | superseded
baseline-date: 2026-12-09
approved-by: null           # set at 1.0.0
approved-date: null         # set at 1.0.0
owner: Doug Sauder
supersedes: domain-model-v3 (v1 and v2 removed; see git history)
---

# Discrete-Event Simulation Model: Contact Center Simulator

## 1. Purpose, Scope, and Conventions

This document defines the domain model for a discrete-event simulation of a contact
center. It describes what the simulated contact center contains, how its parts behave,
what inputs drive it, and what it measures. It is the shared vocabulary and reference
for the Spec-Kit specifications that follow, and for judging whether the simulator’s
behavior is correct.

The model is abstract. It describes the contact center as the simulation sees it, not
how the simulator is built.

### 1.1. In Scope

- **Inbound Voice Calls** - This model covers only inbound voice calls.
- **Entities** - The actors and objects in the simulated contact center (Callers, Calls,
  Agents, Queues, the Contact Center), their attributes, their states, and the
  relationships between them.
- **Events** - The notable events that happen in the contact center. Events change the
  state of one or more entities, are recorded as the essential simulation outputs, and
  are the basis for metrics.
- **Behaviors** - The rules that determine how entities respond to Events, including
  routing, queueing, blocking, and abandonment.
- **Parameters** - The inputs that make up a Scenario: the time frame, Call Volume,
  probability distributions, Queue settings, and Agent schedules.
- **Metrics** - The outputs the simulation reports, and what each one means.
- **Assumptions** - Simplifications the model makes.

### 1.2. Out of Scope

- **Other Channels** - Communication channels such as email, messaging, or outbound
  calls are out of scope.
- **Implementation** - Data structures, storage, how values are represented, which side
  of a relationship “owns” it, and how metrics are computed from simulation output (data
  collection, aggregation, algorithms). What each metric means — which Calls or time
  periods it counts, and its numerator and denominator — is in scope (§9).
- **Simulation engine mechanics** - Event scheduling, the simulation clock, random
  number generation, how seeds are derived and used, and variance-reduction techniques
  such as common random numbers. (That a seed makes a Replication repeatable and
  Scenarios comparable is part of the model (§3.3).)
- **Interfaces** - UI, CLI, APIs, and input/output file formats.
- **The staffing planner** - Using simulation results to recommend staffing levels or
  schedules. That belongs to a separate downstream specification.
- **Spec-Kit artifacts** - Feature specs, plans, and tasks. Those are derived from this
  document but are not part of it.

### 1.3. Scope Guidance

When it’s unclear whether a detail belongs in this document, ask: *Does it change what
the simulated contact center does, or what a metric means?*

- If yes, it belongs here. Examples: whether an Agent can be offered a second Call while
  the first is ringing; whether a Caller can release a Call while it is ringing.
- If it only changes how the simulator stores, represents, or computes something, it
  belongs in the design document. Examples: how an unbounded queue capacity is encoded;
  how the Agent-Queue membership is kept consistent in memory.

Relationships are described from the point of view of each entity involved. For example,
an Agent knows the Queues he has joined, and a Queue knows the Agents that have joined
it. Both describe the same relationship.

### 1.4. Conventions

When a term (word or phrase) refers to a concept defined in this model, the term is
capitalized. For example, a “Queue” is an object that is explicitly defined by the
model, whereas a “queue” is to be understood in a general sense.

The table below describes the other conventions used in this document.

| Kind | Notation | Examples |
|---|---|---|
| Entity | Capitalized, regular face | Caller, Call, Agent, Queue, Contact Center |
| Other defined term | Capitalized, regular face | Wait Time, Occupancy, Scenario |
| Attribute or Scenario parameter | camelCase, lowercase first letter, italic | *activityState*, *arrivedAt*, *patience* |
| Qualified attribute | Entity name, a period, then the attribute | Call.*state*, Agent.*activityState* |
| State or *disposition* value | Capitalized, italic, spaces allowed | *Alerting*, *Not Ready*, *Logged In*, *Abandoned* |
| Event | Capitalized, with spaces, regular face, in the form Actor (past tense) Verb Object | Agent Answered Call, CC Blocked Call |
| Duration | Defined term ending in *Time* | Talk Time, Handle Time |

Remarks:

- Attribute names are conceptual names for the model’s properties. They are not
  necessarily the field names an implementation uses (§1.2), although a name that
  maps to its field name mechanically, such as *activityState* to a field named
  activityState or activity_state, is encouraged.
- An Entity’s attribute and a Scenario parameter that sets it share one name. For
  example, a Queue’s *capacity* is both a Queue attribute and a Scenario parameter.
- A plural attribute name, such as *queues*, *calls*, or *agents*, holds a collection.
  A singular name that matches an Entity, such as *caller*, *queue*, or *agent* on a
  Call, refers to one Entity of that kind.
- Write the qualified form only when a bare name could be ambiguous. For example,
  *identity* and *state* appear on several Entities.
- Attribute names are written in camelCase, and a hyphenated defined term loses its
  hyphen. For example, *wrapUpEndedAt* belongs to Wrap-up, and
  *wrapUpTimeDistribution* sets Wrap-up Time.
- A State or *disposition* value is italic when it names the value itself, as in “the
  Agent is *Ready*” or “set *disposition* to *Abandoned*”. The defined terms Abandoned
  Call and Blocked Call are regular face.
- Italics also mark the first use of a term and rare emphasis. The camelCase form tells
  an attribute apart from these.
- In Event names, CC abbreviates Contact Center. No other Actor is abbreviated.

Names distinguish durations from points in time, but context does the main work:

- A defined term ending in *Time* is a duration. Examples: Talk Time, Wait Time,
  Handle Time, and Wrap-up Time. This follows standard contact center usage.
- An attribute that records when something happened has a past-tense name ending in
  *At*. Examples: *arrivedAt* and *answeredAt*.
- An attribute that sets when something is planned to happen begins with *scheduled*.
  Examples: *scheduledShiftEnd* and *scheduledClosing*.
- A planned point and the recorded point it corresponds to are different values and
  may differ. For example, a break may start later than its *scheduledStart* (§6.2).
  Recorded points are authoritative in the Event History.

This rule applies only to defined terms. The word “time” in ordinary phrases, such as
“over time” or “at any time”, keeps its everyday meaning. Standard industry names that
do not follow the pattern, such as ASA (Average Speed of Answer), are kept as they are.


## 2. Glossary

This section defines the terms that are fundamental to the domain model. By explicitly
identifying these terms, we can use them consistently, not only in this domain document,
but also in other documents and in code. This section provides short definitions and
serves as a quick reference. Other sections provide more complete descriptions of the
terms.

### 2.1. Contact Center Domain Terms

Concepts:

- **Contact Center** - A software application that receives Calls and connects them to
  Agents (§5.1.2).
- **Caller** - A person who places a Call to the Contact Center (§5.1.1).
- **Call** - A Caller’s attempt to establish a voice session with an Agent. Not every
  attempt succeeds: a Call may be *Blocked*, *Abandoned*, or *Answered* (§5.2.1).
- **Agent** - A person who answers and handles Calls (§5.1.3).
- **Queue** - A software component that implements a queue where Calls wait for an
  available Agent (§5.2.2).
- **Join / Leave (a Queue)** - The operations by which an Agent starts or stops taking
  Calls from a Queue.
- **Routing** - The act of the Contact Center selecting an available Agent for a Call
  and alerting that Agent.
- **Alerting** - The period after a Call is routed to an Agent and before the Agent
  answers it (for example, the Agent’s phone is ringing). The Call and the Agent are
  both *Alerting* during this period.
- **Wait Time** - The length of time a Caller waits for an Agent to answer. For an
  answered Call, it’s measured from *arrivedAt* to *answeredAt*. For an Abandoned Call,
  it’s measured from *arrivedAt* to *releasedAt*.
- **Alert Time** - The length of time a Call spends *Alerting*, measured from
  *alertedAt* to *answeredAt*. An *Alerting* Call has been routed and has an assigned
  Agent, so Alert Time is a measurable quantity for both Calls and Agents.
- **Talk Time** - The length of time an Agent spends connected to a Call, measured from
  *answeredAt* to *releasedAt*.
- **Wrap-up** - The work an Agent does after a Call is released and before taking
  another Call, such as entering notes. Also called after-call work (ACW) elsewhere in
  the industry.
- **Wrap-up Time** - The length of time an Agent spends in Wrap-up for one Call,
  measured from *releasedAt* to *wrapUpEndedAt*.
- **Handle Time** - The total Agent time a Call consumes, equal to Talk Time plus Wrap-up Time.
- **Disposition** - The final outcome of a Call: *Completed*, *Abandoned*, or *Blocked*.
- **Abandoned Call** - A Call the Caller releases while it is waiting in a Queue. (Note: A
  Caller cannot release a Call while it is *Alerting*, so every Abandoned Call is
  released from the Queue.)
- **Blocked Call** - A Call the Contact Center rejects on arrival, typically because the
  destination Queue is full.
- **Policy** - A configurable rule set that governs Contact Center behavior. The
  Queueing Policy covers routing, blocking, and Queue capacity. The Staffing Policy
  covers how many Agents are working, and when (§6).
- **Interval** - A fixed period, commonly 15 or 30 minutes, over which input parameters
  are held constant and metrics are reported. (Note: Each Call belongs to exactly one
  Interval: the one containing its *arrivedAt* (§9.2).)

Metrics:

- **Call Volume** - The number of Calls the Contact Center receives in an Interval (§8.2).
- **AHT (Average Handle Time)** - The mean Handle Time of the answered Calls that
  belong to an Interval.
- **ASA (Average Speed of Answer)** - The mean Wait Time of the answered Calls that
  belong to an Interval.
- **Service Level (SL)** - The percentage of Calls answered within the *Service Level
  Threshold*, a duration such as 20 seconds. Which Calls are counted, and how Abandoned
  and Blocked Calls are treated, is defined in 9.3.1. A goal such as “80% within 20
  seconds” is a Service Level Target. A target is compared with the metric; it is not
  the metric itself, and it is not part of the Scenario (§8.7).
- **Abandonment Rate** - The fraction of non-Blocked Calls that end *Abandoned*.
- **Block Rate** - The fraction of received Calls that end *Blocked*.
- **Queue Length** - The number of Calls waiting in a Queue at a given moment. Per
  Interval it is summarized as a time-weighted average and a maximum (§9.3.2). Only
  *Queued* Calls count: a Call leaves the Queue when it is routed, so an *Alerting* Call
  is not part of Queue Length.
- **Occupancy** - The fraction of an Agent’s available time spent on Calls. The
  numerator is time in *Alerting*, *Busy*, and *Wrap-up*. The denominator is time in
  *Ready*, *Alerting*, *Busy*, and *Wrap-up*. *Not Ready* time is excluded. *Alerting*
  counts as time spent on Calls because an Alerting Agent cannot take another Call.
  (Some ACDs report ringing time as available time, so their Occupancy can be slightly
  lower than this model’s.)
- **Utilization** - The fraction of an Agent’s logged-in time spent on Calls. The
  numerator is the same as for Occupancy. Unlike Occupancy, the denominator includes
  *Not Ready* and *Inactive* time. The industry uses these two terms inconsistently, so
  this document uses these definitions.

### 2.2. Simulation Terms

- **Entity** - Any Actor or Object in the model (§5). Note that simulation
  literature often uses “entity” narrowly, for the items that flow through the system
  (here, Calls). This document uses it in the broader sense.
- **Actor** - An Entity that initiates Events: a Caller, an Agent, or the Contact
  Center.
- **Object** - An Entity that is acted on but does not initiate Events: a Call or a
  Queue.
- **Attribute** - A named property of an Entity, such as a Caller’s *patience* or a
  Call’s *identity*.
- **State** - The value of an Entity’s *state* Attribute at a point in time. Examples
  are an Agent’s *activityState* and a Call’s *state*.
- **Event** - A point-in-time occurrence that changes the State of one or more
  Entities. Events are listed (§4).
- **Transition** - A change from one State to another, triggered by an Event and
  sometimes subject to a condition. Transitions are specified (§5).
- **Distribution** - A probability distribution from which the simulation samples
  random values, such as a Caller’s *patience*. Distributions are specified (§8).
- **Simulation Time** - The model’s clock: the time of day in the modeled Contact
  Center, with no date and no time zone, on which all points in time, such as
  *arrivedAt*, are recorded. It is also expressed as an *offset* from *scheduledOpening*
  (§8.1). No point in time is earlier than *scheduledOpening*. It is not execution
  time, which is how long a run takes on a computer.
- **Scenario** - A complete set of Parameter values that apply to each Replication in an Ensemble.
   “Complete” means the model has no hidden defaults: everything that
  affects what the simulated contact center does is set in the Scenario. Two
  Replications of the same Scenario differ only in their random values. The Scenario’s Parameter
  values are listed (§8).
  Note: In design of experiments this is called a *design point*; elsewhere it is often called a *configuration*. This document uses only Scenario.
- **Parameter** - A value set by the Scenario. A value belongs in the Scenario if it can
  differ between Scenarios and changes what happens in a Replication. A rule the model
  fixes, such as FIFO Call selection (§6.1), is not a parameter: it cannot vary, so it
  is not a hidden default. A value that changes only how Replications are run or how
  results are measured, such as the number of Replications or the Service Level
  Threshold, is not a parameter either (§8.7). An Attribute differs from a
  parameter: it is a property of an Entity, which may be set from a parameter (for
  example, a Queue’s *capacity*) or may change during a Replication (for example, an
  Agent’s *activityState*).
- **Replication** - One independent execution of the model for a given Scenario. Because
  inputs are random, each Replication produces different results. Metrics are
  computed for each Replication and then summarized across Replications; Calls are
  not pooled across Replications.
- **Ensemble** - A set of Replications of one Scenario, each with a different random
  seed. An Ensemble is the unit over which per-Replication metrics are summarized (mean,
  standard deviation, confidence interval; §9.1). The term is borrowed from weather
  and climate modeling, where it means the same: runs of one configuration that differ
  only in their random values.
- **Experiment** - A set of Ensembles, one per Scenario, run together for comparison.
  For example, 38 to 46 Agents in steps of 2. This is the sense used in design of
  experiments. Note: How randomness is shared across Scenarios is a design concern (§1.2).
- **Event History** - The record of one Replication: every Event that occurred, the
  Simulation Time at which it occurred, and the Entities it involved.

## 3. Simulation Framework

### 3.1. Concepts

The main purpose of the simulator is to generate reliable statistical information about
the performance of a Contact Center. To achieve this goal, the simulator executes
repeated simulation "runs", which we call *Replications*, and we take statistical
measurements across Replications. Simply stated, the simulator implements Monte Carlo
methods.

The diagram below depicts basic execution concepts in the simulation framework.
*Parameters* (§8) are the configuration settings that control the behavior of the
simulation. A *Scenario* aggregates all the Parameter values needed to control a single
Replication. An *Ensemble* aggregates all the Replications that share the same Scenario.
An *Experiment* aggregates one or more Ensembles, allowing a user to compare statistics
across different Scenarios.

During a Replication, the simulator generates numerous Events, which it records in an
*Event History*. Processing components (separate from the simulator) can use the Event
History to generate statistical summary information (§9).

```mermaid
classDiagram
    direction LR
    Scenario "1" *-- "1..*" Parameter : contains
    Scenario "1" <-- "0..*" Ensemble : uses
    Experiment "0..1" o-- "1..*" Ensemble : contains
    Ensemble "1" *-- "1..*" Replication : contains
    Replication "1" *-- "1" EventHistory : records

    class Scenario {
        id
    }
    class Ensemble {
        replicationCount
    }
    class Replication {
        index
        seed
    }
```

Formal definitions are below:

- **Simulation Time** - The simulation’s clock. The time at which each Event occurred
  in the Event History is taken from Simulation Time, as are Call-related points in
  time (such as *arrivedAt*). It is a time of day with no date and no time zone, and is
  also expressed as an offset from *scheduledOpening* (§8.1). No point in time is earlier
  than *scheduledOpening*. Simulation Time is not execution time, which is how long a run
  takes on a computer.
- **Scenario** - A complete set of Parameter values that apply to each Replication in an
   Ensemble. “Complete” means the model has no hidden defaults: everything that affects
  what the simulated contact center does is set in the Scenario. Two Replications of the
  same Scenario differ only in their random values. The Scenario’s Parameter values are
  listed (§8). Note: In the design of experiments this is called a *design point*;
  elsewhere it is often called a *configuration*. This document uses only the term
  Scenario.
- **Parameter** - A value set by the Scenario. A value belongs in the Scenario if it can
  differ between Scenarios and changes what happens in a Replication. A rule the model
  fixes, such as FIFO Call selection (§6.1), is not a Parameter: it cannot vary,
  so it is not a hidden default. A value that changes only how Replications are run or
  how results are measured, such as the number of Replications or the Service Level
  Threshold, is not a Parameter either (§8.7). An Attribute differs from a
  Parameter: it is a property of an Entity, which may be set from a Parameter (for
  example, a Queue’s *capacity*) or may change during a Replication (for example, an
  Agent’s *activityState*).
- **Replication** - One independent execution of the model for a given Scenario. Because
  the simulation is driven by pseudorandom numbers, each Replication has a different
  seed and produces different results.
- **Ensemble** - A set of Replications of one Scenario, each with a different random
  seed. An Ensemble is the unit over which per-Replication metrics are summarized (§9.1). The term is borrowed from weather and climate modeling, where it means the same:
  runs of one configuration that differ only in their random values.
- **Experiment** - A set of Ensembles, one per Scenario, run together for comparison.
  For example, an Experiment may vary the number of Agents between 38 to 46 in steps of
  2. Scenarios in an Experiment are comparable (§3.3).
- **Event History** - The generated output of one Replication: every Event that
  occurred, including the Simulation Time at which it occurred and the Entities it involved. The simulation
  produces it from a Scenario and the execution settings (§8.7). Every Metric can be
  computed from the Event History, the Scenario, and the measurement settings (§8.7).

Remarks:

- A Scenario is identified by an *id*, which may be tied to a version when Scenarios are
  kept under version control. Many Ensembles can use the same Scenario; each Ensemble
  has exactly one.
- An Ensemble may be run on its own, outside any Experiment. An Experiment has one or
  more Ensembles, each with its own Scenario.
- A Replication belongs to exactly one Ensemble and is identified by its index within
  it. Each Replication has its own Event History and Measurements. An Ensemble
  has one Ensemble Summary, summarized from its Replications’ values. The
  processing that produces them is described (§3.2).

### 3.2. Processing

The diagram below depicts the processing that generates the desired statistical data.
The rounded boxes are processing steps. The rectangles are data.

```mermaid
flowchart LR
    Scenario[Scenario]
    Exec[Execution settings]
    MeasSet[Measurement settings]
    Sim([Simulation])
    EH[Event History<br/>per Replication]
    Calc([Metric calculation])
    Meas[Measurements<br/>per Replication]
    Summ([Summarization])
    ES[Ensemble Summary<br/>per Ensemble]

    Scenario --> Sim
    Exec --> Sim
    Sim --> EH
    EH --> Calc
    Scenario --> Calc
    MeasSet --> Calc
    Calc --> Meas
    Meas --> Summ
    Summ --> ES
```

The processing steps include simulation, metric calculation, and summarization. The
simulation takes a Scenario (with its Parameters) and execution settings (§8.7) as input
and runs multiple Replications. For each Replication, it generates an Event History.
Metric calculation takes an Event History and measurement settings (§8.7) as input and
generates measurements, one set of measurements for each Replication. The summarization
processing calculates statistics across the sets of measurements to generate an Ensemble
Summary.

### 3.3. Repeatability and Comparability

Each Replication has a random *seed* (§8.7). Together with the Scenario, the seed
determines every random value in the Replication.

A planner uses the simulator to compare Scenarios, for example two Agent schedules for
the same day. The comparison is meaningful only if a difference in results comes from a
difference between the Scenarios, and not from different Calls arriving. Three rules follow.

- **SIM-1. Repeatable.** Two Replications of the same Scenario that have the same seed
  produce the same Event History.
- **SIM-2. Comparable.** Two Replications that have the same seed, and whose Scenarios have
  the same time frame and demand (§8.1, §8.2), have the same Call arrival times, whatever
  the Scenarios' other Parameters are. A change to Agent schedules, Queue settings, or
  distributions never moves the arrival time of a Call.
- **SIM-3. Same Calls.** A Call's random attributes (*patience*, *complexity*,
  *prescribedAlertTime*, and *requiredWrapUpTime*; §5.1.1, §5.2.1.2) are determined by the Replication's
  seed and the Call's position in the arrival order. Nothing that happens to the Call,
  such as being routed, queued, blocked, or answered, changes them. Two Replications
  that satisfy SIM-2, and whose Scenarios have the same distributions (§8.3, §8.4),
  therefore assign each Call the same random attributes, whatever the Scenarios' Agent
  schedules, Agent skills, and Queue capacity are.

How the simulator achieves conformance to these rules is a design concern (§1.2).

**Notes**

- Rule SIM-2 is what allows paired comparison. For example, a simulation report may
  compare Scenario A to Scenario B. The two Scenarios have the same number of
  Replications, and each corresponding pair of Replications (Replication *i* in Scenario
  A and Replication *i* in Scenario B) has the same seed, yielding the same Call arrival
  times. The identical Call arrival times remove differing arrival times as a factor in
  differing outcomes.
- Rule SIM-3 extends SIM-2 to other Call or Call-related attributes and achieves a
  similar goal: to remove differing values of these attributes, which could otherwise be
  a factor in differing outcomes.
- If two Scenarios differ in a distribution, SIM-3 does not say how the affected values
  compare. That is a design concern (§1.2).

## 4. Events

Being based on a discrete-event simulation model, the simulator is driven by *Events*,
which occur at specific instants in time. As the simulator progresses through a
simulation, it advances its clock in *Simulation Time*, which is distinct from
“execution time.” The time instant that marks the occurrence of each Event is specified in
Simulation Time.

Events are the basis for all Metrics. Every Event is recorded in the Event History with
the Simulation Time at which it occurred, its Actor, its Object (if any), and any other
relevant information. All Metrics are defined in such a way that they can be obtained
from the Event History (§9).

**Important**: This rule imposes a requirement on the Event catalog: Every State change
that a Metric could depend on must be caused by an Event, because a State change with no
Event cannot be measured. When a new behavior is added to the model, any new State
change requires a new Event. A Metric that cannot be computed from the existing Events
indicates that the catalog is incomplete.

Every Event in the Event History records its name, its Simulation Time, and its
*sequence number* (§7.1). The “Recorded in Event History” column lists the further
information that each Event records: its Actor, its Object (if any), and any other
relevant information.

| Event | Description | Recorded in Event History | Remarks |
|---|---|---|---|
| **CC Received Call** | The Contact Center received a new incoming Call. | Actor: Contact Center. Object: Call (identity). Also: destination Queue; the Caller's *patience*; the Call’s *complexity*, *prescribedAlertTime*, *requiredWrapUpTime*. | Every Call begins with this Event. |
| **CC Queued Call** | The Contact Center added the Call to a Queue. | Actor: Contact Center. Object: Call. Also: Queue. | When the Contact Center receives a new Call, if there is no Agent available to take the Call, the Contact Center adds the Call to its destination Queue, provided the Queue has not reached its *capacity*. |
| **CC Routed Call** | The Contact Center selected an available Agent to handle the Call. | Actor: Contact Center. Object: Call. Also: Queue; selected Agent; the Call’s *requiredTalkTime*. | When an Agent is available to handle a Call and a Call is available for routing, the Contact Center routes the Call to the Agent. This Event occurs in two situations: (1) the Contact Center receives a new Call and an Agent is available, (2) there is a Call in the Queue when an Agent becomes available. |
| **CC Blocked Call** | The Contact Center blocked a new incoming Call. | Actor: Contact Center. Object: Call. Also: Queue. | When the Contact Center receives a new incoming Call, it may block the Call. In the real world, a Contact Center can block a Call for various reasons. In this simulation, the Contact Center blocks a Call only if the destination Queue is full and there is no Agent available to handle the Call (§6.1).<br/><br/>In this simulation, the Contact Center blocks the Call by applying a treatment, such as an announcement or busy signal, to the Caller. Upon receiving treatment, the Caller releases the Call. |
| **Agent Logged In** | An Agent logged in to start his work shift. | Actor: Agent. | Every Agent starts his work shift by logging in. After logging in, the Agent must join a Queue and become *Ready* before he can handle Calls. Various Agent-related metrics may be measured against the Agent's full work shift. |
| **Agent Joined Queue** | An Agent joined a Queue. | Actor: Agent. Also: Queue. | When an Agent joins a Queue, the Agent becomes listed on the Queue's roster, which contains all the Agents who may handle that Queue's Calls. After logging in, an Agent typically joins one or more Queues. Even when joined to a Queue, the Agent must enter the *Ready* state before he is available to handle Calls. |
| **Agent Answered Call** | An Agent answered a Call. | Actor: Agent. Object: Call. | An Agent answers a Call. This Event marks the beginning of a (voice) conversation between the Agent and the Caller. |
| **Caller Released Call** | A Caller released a Call. | Actor: Caller. Object: Call. Also: Agent, if an Agent handled the Call. | This Event ends the Call from the Caller's perspective. If an Agent handled the Call, the Agent continues to engage with the Call to complete Wrap-up. |
| **Agent Completed Wrap-Up** | An Agent completed the Wrap-up activity. | Actor: Agent. Object: Call. | After the Caller releases the Call, the Agent completes Wrap-up activity. This Event marks the end of Wrap-up. |
| **Agent Requested Not Ready** | An Agent requested to become *Not Ready*. | Actor: Agent. | If an Agent is in *Alerting*, *Busy*, or in *Wrap-up* state, he cannot immediately become *Not Ready*. After this Event occurs, the Agent moves to *Not Ready* instead of *Ready* at the next available opportunity.<br/>This Event may occur, for example, when an Agent's break is scheduled to begin and the Agent is currently handling a Call. |
| **Agent Became Not Ready** | An Agent became *Not Ready*. | Actor: Agent. | An Agent became *Not Ready* and is unavailable to handle a Call. In a real-world contact center, an Agent may become *Not Ready* so that he can take a break, attend training, or otherwise disengage from handling Calls. The Agent remains joined to one or more Queues while in the *Not Ready* state. |
| **Agent Became Ready** | An Agent made himself available to handle Calls. | Actor: Agent. | An Agent became *Ready* and is available to handle a Call. This Event occurs, for example, after an Agent's break ends. The Agent must be joined to a Queue before he can become *Ready*. |
| **Agent Left Queue** | An Agent left (unjoined) a Queue. | Actor: Agent. Also: Queue. | After this Event, the Agent is no longer on the roster to handle Calls for that Queue.<br/>See also Note 2 below. |
| **Shift Ended** | An Agent’s scheduled work shift ended. | Actor: Agent. | This Event marks the end of an Agent's *scheduled* shift, but not necessarily his *actual* shift, due to overtime. See Note 3 below.<br/>When an Agent's scheduled shift ends, the Agent follows an end-of-shift procedure that involves completing any current Call handling activity, leaving all joined Queues, and logging out (§6.2). |
| **Agent Logged Out** | An Agent logged out. | Actor: Agent. | The Agent logged out and his actual shift ended. |

**Notes**

1. This Event can happen immediately after CC Received Call if an Agent is available to
   handle the Call. Alternatively, if the Call is in a Queue, the Event occurs immediately
   after an Agent becomes available. In either case, the Call has an associated
   destination Queue. When a Call is routed, it is removed from the Queue’s *calls* and
   does not remain in the Queue while *Alerting* (§5.2.2).

2. Agent Left Queue can occur in any *activityState* except *Inactive*. It stops new
   Calls from that Queue but does not affect a Call the Agent is already handling (§5.1.3). When the shift ends, the Staffing Policy produces it (§6.2).

3. There is no Shift Started Event to correspond with the Shift Ended Event. An Agent's
   shift starts when the Agent first logs in, as recorded by the Agent Logged In Event,
   and ends when the Agent logs out, as recorded by the Agent Logged Out Event. Also,
   the Shift Ended Event marks the end of an Agent's scheduled shift, but not
   necessarily his actual shift, due to overtime (§6.2).
   

## 5. Entities

Entities model real-world "things" that participate in a Contact Center. This domain model
separates Entities into Actors (Entities that can initiate actions) and Objects (Entities that
are the object of actions).

Every Entity has a unique identity, which is recorded in log messages and Event History.

### 5.1. Actors

#### 5.1.1. Caller

A *Caller* is a person who makes a Call. In this domain model, a Caller makes exactly
one Call to the Contact Center.

A Caller’s behavior is controlled by one Attribute, *patience*, which is sampled when
the Call arrives from the *patienceDistribution* of the Call’s destination Queue
(§5.2.2, §8.3). The *patience* attribute determines how long the Caller will wait before
releasing a Queued Call.

In this model, a Call ends only when its Caller releases it, which may happen in three
different situations. First, when the Contact Center blocks the Call, it provides a
treatment (such as an announcement or busy signal) to the Caller, inducing the Caller to
release the Call. Second, when the Call remains in its Queue too long, as determined by
the Caller’s *patience* attribute, the Caller releases the Call before it’s routed.
Lastly, if the Call is answered, the Caller releases the Call after talking with the
Agent for *requiredTalkTime* (duration). In this model, a Caller cannot release an Alerting
Call.

**Attributes**

- *identity* - A unique identifier for the Caller. This value may be recorded in log
  messages or simulation output.
- *patience* - How long the Caller will wait in the Queue before releasing the Call. It
  is measured from the *arrivedAt* (§5.2.1.2). *patience* can be unlimited,
  meaning the Caller never abandons the Call.

**Notes**

- The simulator sets *patience* when the Contact Center receives the Caller's Call.
  This behavior satisfies rule SIM-3 (§3.3).
- The Caller releases a *Queued* Call (Caller Released Call, *disposition* *Abandoned*)
  when *patience* has elapsed after the *arrivedAt*, unless the Call is routed first. A
  Call that is routed or Blocked on arrival never uses *patience*.
- A Caller cannot release an *Alerting* Call. This is a simplifying assumption. We
  assume that while the Call is *Alerting*, the Caller hears ringback, announcement, or
  other treatment that indicates (to the Caller) that his Call will be answered shortly.


#### 5.1.2. Contact Center

A Contact Center is a software application that receives Calls and connects them to
Agents. When a new Call arrives and an Agent is available, the Contact Center
immediately routes the Call (to an available Agent). When no Agent is available, the
Contact Center adds the Call to the destination Queue to wait for an Agent. When an
Agent becomes available, the Contact Center routes the Call to that Agent. The Contact
Center may manage multiple Queues, each according to its Queueing Policy (§6).

In this model, there is only one Contact Center.

**Attributes**

- *queues* - The Queues managed by the Contact Center.
- *agents* - The complete list of Agents that are in the simulation.

**Notes**:

- The Contact Center maintains a complete list of Agents, including Agents that have not
  logged in or joined a Queue.

#### 5.1.3. Agent

##### 5.1.3.1. Overview

An Agent handles Calls. To handle a Call, an Agent answers the Call and remains on the
Call until the Caller releases it. After the Caller releases the Call, the Agent
completes Wrap-up before becoming available to handle another Call.

An Agent conducts all his activity in a work shift, which has a scheduled start and a scheduled end. The actual shift starts at the scheduled start time and ends at the scheduled end time, provided the Agent is not needed for overtime activities (§6.2). At the start of his actual shift, the Agent logs in; at the end, he logs out.

An Agent *joins* one or more Queues. When an Agent joins a Queue, he can handle Calls received for that Queue. An Agent may *leave* (unjoin) a Queue.

An Agent has the attributes and state described below.

##### 5.1.3.2. Attributes and State

**Attributes**

- *identity* - A unique identifier for the Agent. This identifier can appear in log
  messages or simulation output. It may be used to generate per-Agent metrics.
- *skill* - A positive number that represents a measure of the Agent's ability (*e.g.*
  experience or training). In the simulation, Agent *skill* determines how efficiently
  the Agent handles Calls, quantified as *requiredTalkTime*. An Agent with *skill* 2.0 completes
  a Call with half the *requiredTalkTime* of an Agent with *skill* 1.0 (the baseline).
- *queues* - The list of Queues the Agent has joined.
- *sessionState* - A dynamic state attribute that tracks an Agent’s work availability. (See values below.)
- *activityState* - A dynamic state attribute that tracks an Agent’s work activity. (See values below.)

An Agent’s request to go *Not Ready*, and the end of an Agent’s shift, can arrive while
the Agent is working a Call. The Agent honors such a request at the next opportunity
(§5.1.3.3, §6.2).

**State**

Session State:

- *Logged In* - The Agent can join a Queue and handle Calls.
- *Logged Out* - The Agent is not joined to any Queues, cannot join any Queues, and
  cannot handle Calls.

Activity State:

- *Inactive* - The Agent has not joined any Queue and is not handling a Call.
- *Ready* - The Agent is currently ready to handle a Call.
- *Alerting* - The Contact Center has routed a Call to the Agent, but the Agent has not
  yet answered.
- *Busy* - The Agent is currently handling a Call.
- *Wrap-up* - The Agent is performing Wrap-up activity. In this state, the
  Agent is unable to handle a new Call.
- *Not Ready* - The Agent is not ready to handle a Call (for example, on a
  break).

**Notes**:

- In the MVP, an Agent can join only one Queue.
- An Agent must leave all Queues before he can log out.
- An Agent handles at most one Call at a time. The Contact Center routes a Call only to
  an Agent whose *activityState* is *Ready* and who has joined the Call’s Queue. Such an
  Agent is called an available Agent. An Agent who is *Alerting*, *Busy*, in
  *Wrap-up*, or *Not Ready* is not offered another Call.
- The *Alerting* state tracks the *Alerting* state of the Call. During this time, the
  Contact Center can provide to the Agent a whisper message or information about the
  Caller.

##### 5.1.3.3. Agent State Transitions

The diagram shows the main flow of an Agent’s activity. It is deliberately not a
complete state machine: the rules below it state how the exceptions behave. If the
diagram and the rules ever disagree, the rules govern.

Transition labels are Events (§4). Labels in square brackets are conditions.
Every state except *Logged Out* is within *Logged In*.

```mermaid
stateDiagram-v2
    state "Logged Out" as LoggedOut
    state "Not Ready" as NotReady
    state "Wrap-up" as WrapUp

    [*] --> LoggedOut
    LoggedOut --> Inactive : Agent Logged In
    Inactive --> Ready : Agent Joined Queue
    Ready --> Alerting : CC Routed Call
    Alerting --> Busy : Agent Answered Call
    Busy --> WrapUp : Caller Released Call
    WrapUp --> Ready : Agent Completed Wrap-Up
    WrapUp --> NotReady : Agent Completed Wrap-Up [Not Ready requested]
    WrapUp --> Inactive : Agent Completed Wrap-Up [no Queues]
    Ready --> NotReady : Agent Became Not Ready
    NotReady --> Ready : Agent Became Ready
    Ready --> Inactive : Agent Left Queue [last Queue]
    NotReady --> Inactive : Agent Left Queue [last Queue]
    Inactive --> LoggedOut : Agent Logged Out
```

Rules:

- **AGT-1. One Call at a time.** An Agent handles at most one Call at a time. The
  Contact Center offers a Call only to an available Agent (see Notes above).
- **AGT-2. A Call runs its course.** An Agent who is routed a Call goes through
  *Alerting*, *Busy*, and *Wrap-up*, and is offered no other Call until Wrap-up is
  complete.
- **AGT-3. Going Not Ready.** A *Ready* Agent can go *Not Ready* at once. An Agent who
  is *Alerting*, *Busy*, or in *Wrap-up* must finish the Call-related activity first:
  when Wrap-up ends, the Agent goes *Not Ready* instead of *Ready*, even if Calls are
  waiting. A request to go *Not Ready* never interrupts a Call.
- **AGT-4. Leaving a Queue never disturbs a Call in hand.** An Agent can leave a Queue
  at any time. Leaving stops the Contact Center from routing more Calls from that Queue
  to the Agent. A Call the Agent is already handling stays with the Agent (the Call’s
  *agent* attribute) through answer, Talk Time, and Wrap-up.
- **AGT-5. *Inactive* means no Queues.** An Agent who has joined no Queue is *Inactive*.
  An Agent who leaves the last Queue while *Ready* or *Not Ready* becomes *Inactive* at
  once. An Agent who leaves it while *Alerting*, *Busy*, or in *Wrap-up* keeps that
  state, and becomes *Inactive* (not *Ready* or *Not Ready*) when Wrap-up ends.
- **AGT-6. Logging out.** An Agent logs out only when *Inactive*: joined to no Queue and
  holding no Call.
- **AGT-7. End of shift.** When the Agent’s scheduled shift ends, the Agent finishes any
  Call-related activity, leaves all Queues, and logs out, as soon as the Staffing
  Policy allows (§6.2). The end of the shift does not change the Agent’s state by itself,
  and it cancels a request to go *Not Ready* that has not yet taken effect. An Agent
  can therefore work past the scheduled end of the shift (overtime).

**Notes**:

- The Staffing Policy (§6.2) generates the Events that start and end breaks and that
  release an Agent at the end of a shift. Agent Left Queue can occur in any
  *activityState* except *Inactive*.

##### 5.1.3.4. Measured Times

The timeline below shows one Agent over about 13 minutes: the Agent joins a Queue,
handles two Calls, requests Not Ready during the 2nd Call, takes a break, and then
becomes Ready again. Each lane shows the time spent in one *activityState*. The
lower three lanes show the time that feeds Occupancy and Utilization (§2.1).

```mermaid
---
config:
  gantt:
    displayMode: compact
    leftPadding: 170
  themeVariables:
    sectionBkgColor: "#c9d6f0"
    altSectionBkgColor: "#ffffff"
    sectionBkgColor2: "#c9d6f0"
  themeCSS: ".section0, .section1, .section2, .section3 { opacity: 0.35; }"
---
gantt
    title Agent activity: measured times (example)
    dateFormat HH:mm:ss
    axisFormat %M:%S
    tickInterval 1minute

    section Inactive
    Inactive            :i1, 00:00:00, 00:00:30

    section Ready
    Ready               :r1, 00:00:30, 00:01:30
    Ready               :r2, 00:05:45, 00:06:15
    Ready               :r3, 00:12:30, 00:13:20

    section Alerting (Alert Time)
    1st Call            :active, a1, 00:01:30, 00:01:45
    2nd Call            :active, a2, 00:06:15, 00:06:30

    section Busy (Talk Time)
    1st Call            :active, b1, 00:01:45, 00:04:45
    2nd Call            :active, b2, 00:06:30, 00:08:30

    section Wrap-up (Wrap-up Time)
    1st Call            :active, w1, 00:04:45, 00:05:45
    2nd Call            :active, w2, 00:08:30, 00:09:30

    section Not Ready
    Not Ready           :n1, 00:09:30, 00:12:30

    section On Calls
    On Calls            :crit, o1, 00:01:30, 00:05:45
    On Calls            :crit, o2, 00:06:15, 00:09:30

    section Available
    Available           :done, v1, 00:00:30, 00:09:30
    Available           :done, v2, 00:12:30, 00:13:20

    section Logged In
    Logged In           :done, l1, 00:00:00, 00:13:20
```

- *On Calls* is time in *Alerting*, *Busy*, and *Wrap-up*: 4:15 + 3:15 = 7:30.
- *Available* adds *Ready* time to *On Calls*: 7:30 + 2:20 = 9:50.
- *Logged In* adds *Not Ready* and *Inactive* time: 9:50 + 3:00 + 0:30 = 13:20.
- Occupancy = 7:30 / 9:50 = 76%. Utilization = 7:30 / 13:20 = 56%.

### 5.2. Objects

#### 5.2.1. Call

##### 5.2.1.1. Overview

A Call represents a Caller’s attempt to talk to an Agent. A Caller places only one Call
and may talk to only one Agent. The Call succeeds when the Caller actually talks to an
Agent (see note 1). The attempt may also fail, such that the Caller does not talk to an
Agent (details below). In the former case, the Call has an associated Agent; in the
latter, it does not.

Every Call has a destination Queue. The Queue is where the Call waits, if necessary, for
an Agent (see note 2). The Queue also defines the roster of Agents who may answer the Call
as well as the random distributions (§8.4) that determine the values of some of the Call's
attributes (*complexity*, *prescribedAlertTime*, *requiredWrapUpTime*) and the Caller's *patience*.

Calls are the basis for many key performance statistics, such as Average Speed of Answer
(mean Wait Time) and Abandonment Rate. To facilitate these statistical measurements,
every Call records relevant points in time and a disposition, which provide the raw data.
The disposition records the final outcome of the Call, which can be one of these:
- "Blocked" - the Contact Center refused the Call (for example, the destination Queue
  was full)
- "Abandoned" - the Caller released the Call while waiting for an Agent
- "Completed" - an Agent answered (and handled) the Call

The Contact Center moves a Call through a succession of processing stages, which are
tracked via the Call's *state*. The state's values and the transitions between them are
modeled as a finite state machine (FSM). This FSM models the way a Contact Center
manager thinks about the Call processing. (While it may be useful in the simulator's
design, it is primarily a modeling construct.)

Notes:
1. In this model, a Call succeeds when an Agent answers it. Whether the Agent resolves
   the Caller’s problem is outside the model’s scope.
2. If an Agent is immediately available, the Contact Center routes the Call to that
   Agent without adding it to the destination Queue. Such a Call is never *Queued* and
   does not count toward the Queue’s *capacity*.

##### 5.2.1.2. Attributes and State

**Attributes**

- *identity* - A unique identifier for the Call. This identifier can appear in log
  messages or simulation output.
- *caller* - The Caller who placed the Call.
- *queue* - The Call’s destination Queue.
- *agent* - The Agent who answered the Call, if any.
- *complexity* - A measure of the complexity of the Call as it affects the *requiredTalkTime*:
  the greater the *complexity*, the longer the *requiredTalkTime*. If an Agent with *skill* 1.0
  (the baseline) handles the Call, *requiredTalkTime* has a duration numerically equal to the
  *complexity*.
- *prescribedAlertTime* - The amount of time the Call should spend Alerting, were the Contact Center to route it. The value is sampled from *alertTimeDistribution* and is assigned when the Call is received.
- *requiredWrapUpTime* - The amount of time an Agent would spend in Wrap-up, were an Agent to handle the Call. The value is sampled from *wrapUpTimeDistribution* and assigned when the Call is received.
- *requiredTalkTime* - The amount of time an Agent would spend in conversation with the
  Caller, were an Agent to answer the Call. The value is assigned when the Call is
  routed and is computed as *complexity* divided by the Agent's *skill*.
- *state* - The state of the Call. (See below.)
- *arrivedAt* - When the Contact Center received the Call. The model assumes
  the Contact Center instantly processes new incoming Calls. Therefore, if the Call is
  queued, the *arrivedAt* is also when the Call entered the Queue.
- *alertedAt* - When the Contact Center routed the Call to an Agent.
- *answeredAt* - When the Agent answered the Call.
- *releasedAt* - When the Caller released the Call.
- *wrapUpEndedAt* - When the Agent completed Wrap-up for this Call.
- *disposition* - The final outcome of the Call: *Completed* / *Abandoned* / *Blocked*.

**State**

The Call's *state* can assume one of the following values:

- *Initial* - This is the initial state of a new Call.
- *Queued* - The Contact Center added the Call to the destination Queue.
- *Alerting* - The Contact Center routed the Call to an Agent. The Agent has not yet answered the Call.
- *Connected* - The Agent has answered the Call.
- *Released* - The Caller has released the Call.
- *Blocked* - The Contact Center blocked the Call.

**Notes**:

- The random Attributes of a Call are *complexity*, *prescribedAlertTime*, *requiredWrapUpTime*, and the
  Caller’s *patience* (§5.1.1). The simulator samples them and assigns them when the Call
  arrives, even for a Call that never uses them, so that they do not depend on what
  happens to the Call (SIM-3).
- *requiredTalkTime* is not independently random. It combines the Call’s *complexity* (random)
  with the Agent's *skill* (Scenario Parameter). Because it depends on the selected
  Agent, the simulator can assign it only when the Call is routed.
- The model assumes that *prescribedAlertTime* and *requiredWrapUpTime* are not affected by the Agent’s *skill*.
- The model assumes the Caller always releases the Call.
  - Rationale: This assumption allows us to define a single event to end a call, which
    follows a consistent naming convention of `actor action [direct object]`.
- The Call’s *state* ends at *Released*, but for a *Completed* Call, its record is
  complete only when the *wrapUpEndedAt* is set.
- When the Contact Center blocks a Call, it provides a treatment (*e.g.*, an
  announcement or busy tone) to the Caller, who then releases the Call. We consider the
  time between the Contact Center blocking the Call and the Caller releasing the call to
  be out of scope for metrics; therefore, we intentionally model the treatment time to
  be zero (§5.2.1.3).
- The Call's attributes are part of the model, as they facilitate understanding and
  discussion. However, Event History is authoritative for generating Metrics. For
  example, *arrivedAt* is a Call attribute that records when the Contact Center received
  the Call. The authoritative timestamp, however, is the timestamp recorded in the Event
  History for the CC Received Call Event. Similarly, *requiredTalkTime* is a Call attribute, but
  the authoritative value for Talk Time is computed from the Event History as the time
  difference between the Agent Answered Call and the Caller Released Call Events.
  Notwithstanding these observations, the model assumes the Call attribute values and
  the Event History agree.


##### 5.2.1.3. State Transitions

Transition labels are Events (§4). Labels in square brackets are conditions,
and labels in parentheses are the *disposition* the path sets.

```mermaid
stateDiagram-v2
    [*] --> Initial : CC Received Call
    Initial --> Queued : CC Queued Call [no Agent available and Queue not full]
    Initial --> Alerting : CC Routed Call [Agent available]
    Initial --> Blocked : CC Blocked Call [no Agent available and Queue full]
    Queued --> Alerting : CC Routed Call
    Queued --> Released : Caller Released Call (Abandoned)
    Alerting --> Connected : Agent Answered Call
    Connected --> Released : Caller Released Call (Completed)
    Blocked --> Released : Caller Released Call (Blocked)
    Released --> [*]
```

Call State Transitions:

| Current State | Event | Condition(s) | Actions | Next State |
|---|---|---|---|---|
| — (new Call) | CC Received Call | | Set *arrivedAt* / Set *queue* to the destination Queue / Set *complexity*, *prescribedAlertTime*, *requiredWrapUpTime*, and the Caller’s *patience* | *Initial* |
| *Initial* | CC Routed Call | an available Agent has joined the Call’s *queue* | Set *agent* / Set *alertedAt* / Set *requiredTalkTime* | *Alerting* |
| *Initial* | CC Queued Call | no available Agent; Queue is not full | Add Call to Queue’s *calls* | *Queued* |
| *Initial* | CC Blocked Call | no available Agent; Queue is full | | *Blocked* |
| *Queued* | CC Routed Call | | Remove Call from Queue’s *calls* / Set *agent* / Set *alertedAt* / Set *requiredTalkTime* | *Alerting* |
| *Queued* | Caller Released Call | | Remove Call from Queue’s *calls* / Set *releasedAt* / Set *disposition* to *Abandoned* | *Released* |
| *Alerting* | Agent Answered Call | | Set *answeredAt* | *Connected* |
| *Connected* | Caller Released Call | | Set *releasedAt* / Set *disposition* to *Completed* | *Released* |
| *Blocked* | Caller Released Call | | Set *releasedAt* / Set *disposition* to *Blocked* | *Released* |
| *Released* | Agent Completed Wrap-Up | *disposition* is *Completed* | Set *wrapUpEndedAt* | *Released* |

**Notes**:

- The Call’s *disposition* is set by the path into the final state. Released from
  *Queued* is *Abandoned*, from *Connected* is *Completed*, and from *Blocked* is
  *Blocked*. The table sets it on entering *Released*, so every Call that has ended has
  exactly one *disposition*, and a Call that has not ended has none.
- The table lists only Events that change the Call’s *state* or its record. What each
  Event does to the Agent is in 5.1; Agent Answered Call, Caller Released Call, and
  Agent Completed Wrap-Up appear in both tables.
- When timed Events occur is set by the Call’s durations: Agent Answered Call when
  the *prescribedAlertTime* has elapsed after the *alertedAt*, Caller Released Call from
  *Connected* when the *requiredTalkTime* has elapsed after the *answeredAt*, and Agent
  Completed Wrap-Up when the *requiredWrapUpTime* has elapsed after the *releasedAt* (§5.2.1.2). Caller Released Call from *Queued* occurs when the Caller’s *patience* has
  elapsed after the *arrivedAt* (§5.1.1).
- The last row is a self-transition on the final state. The Call’s *state* no longer
  changes after *Released*, but its record is not complete until the Agent finishes
  Wrap-up (§5.2.1.2). The diagram omits this transition.
- *Blocked* lasts zero time: Caller Released Call follows CC Blocked Call immediately,
  so a Blocked Call’s *releasedAt* equals its *arrivedAt*. A real Contact
  Center may play an announcement before disconnecting, but that time does not matter
  here. A Blocked Call does not occupy the Queue or an Agent, and every metric counts it
  by its *arrivedAt*, so a non-zero time would change no result (§9).
- *Initial* lasts zero time, because the model assumes the Contact Center processes
  new Calls instantly (see *arrivedAt* in 5.2.1.2).
- There is no *Alerting* to *Released* transition, because a Caller cannot release an
  *Alerting* Call (§5.1.1).

##### 5.2.1.4. Measurements

Every time measurement of a Call is the difference between two of its recorded points in time. The
timeline below shows a Completed Call. Note that Wait Time and Alert Time overlap: the
Caller is still waiting while the Agent is being alerted. Handle Time (Talk Time plus
Wrap-up Time) is what AHT averages. Service Time, the queueing-theory term (§10),
also includes Alert Time, because the Agent is occupied from the *alertedAt*.

```mermaid
---
config:
  themeVariables:
    sectionBkgColor: "#c9d6f0"
    altSectionBkgColor: "#ffffff"
    sectionBkgColor2: "#c9d6f0"
  themeCSS: ".section0, .section1, .section2, .section3 { opacity: 0.35; }"
---
gantt
    title Completed Call: measured times (example)
    dateFormat HH:mm:ss
    axisFormat %M:%S
    tickInterval 30second

    section Points in time
    arrival             :milestone, t1, 00:00:00, 0s
    alert               :milestone, t2, 00:00:45, 0s
    answer              :milestone, t3, 00:01:00, 0s
    release             :milestone, t4, 00:04:00, 0s
    wrap-up end         :milestone, t5, 00:05:00, 0s

    section Call state
    Queued              :s1, 00:00:00, 00:00:45
    Alerting            :s2, 00:00:45, 00:01:00
    Connected           :s3, 00:01:00, 00:04:00
    Released            :milestone, s4, 00:04:00, 0s

    section Caller
    Wait Time           :crit, c1, 00:00:00, 00:01:00

    section Agent
    Alert Time          :active, a1, 00:00:45, 00:01:00
    Talk Time           :active, a2, 00:01:00, 00:04:00
    Wrap-up Time        :active, a3, 00:04:00, 00:05:00

    section Derived
    Handle Time         :done, d1, 00:01:00, 00:05:00
    Service Time        :done, d2, 00:00:45, 00:05:00
```

An Abandoned Call has only an *arrivedAt* and a *releasedAt*. Its Wait
Time is the whole time it spent Queued, and it has no Alert Time, Talk Time, or Wrap-up
Time. A Blocked Call has no measured times.

```mermaid
---
config:
  themeVariables:
    sectionBkgColor: "#c9d6f0"
    altSectionBkgColor: "#ffffff"
    sectionBkgColor2: "#c9d6f0"
  themeCSS: ".section0, .section1, .section2, .section3 { opacity: 0.35; }"
---
gantt
    title Abandoned Call: measured times (example)
    dateFormat HH:mm:ss
    axisFormat %M:%S
    tickInterval 15second

    section Points in time
    arrival             :milestone, t1, 00:00:00, 0s
    release             :milestone, t2, 00:01:10, 0s

    section Call state
    Queued              :s1, 00:00:00, 00:01:10

    section Caller
    Wait Time           :crit, c1, 00:00:00, 00:01:10
```

#### 5.2.2. Queue

A Queue (object) implements a queue where Calls wait for an available Agent.

**Attributes**

Attributes set by the Scenario (§8.3, §8.4), which do not change during a
Replication:

- *identity* - A unique identifier for the Queue. This identifier can appear in log
  messages or simulation output. In a multi-Queue scenario, the identifier enables
  per-Queue metrics.
- *capacity* - The maximum number of Calls that can wait in the Queue: a non-negative
  integer or unlimited. Zero and unlimited are needed for validation against queueing
  theory (§10).
- *alertTimeDistribution* - The probability distribution from which the *prescribedAlertTime* of
  each Call to this Queue is sampled.
- *complexityDistribution* - The probability distribution from which the *complexity* of
  each Call to this Queue is sampled.
- *wrapUpTimeDistribution* - The probability distribution from which the *requiredWrapUpTime* of
  each Call to this Queue is sampled.
- *patienceDistribution* - The probability distribution from which the *patience* of
  the Caller of each Call to this Queue is sampled (§5.1.1).

Attributes that change during a Replication:

- *calls* - The Calls waiting in the Queue, in order of arrival. It holds only
  *Queued* Calls.
- *agents* - The roster of Agents who have joined the Queue.

**Notes**:

- A Call leaves the Queue when the Contact Center routes it to an Agent (CC Routed Call),
  not when the Agent answers. An *Alerting* Call is therefore not in the Queue’s *calls*
  and does not count toward *capacity* or Queue Length (§6.1).
- The *prescribedAlertTime*, *complexity*, *requiredWrapUpTime*, and *patience* of each Call are sampled from
  this Queue’s distributions when the Call arrives (SIM-3). *requiredTalkTime* follows from the
  *complexity* and the Agent’s *skill* (§5.2.1.2). 5.2.1.3 says when each one takes effect.

## 6. Policies

### 6.1. Queueing Policy

The Queueing Policy decides what happens to a Call on arrival, which Agent gets a Call
(when more than one Agent is available), and which waiting Call an Agent gets (when
there is more than one waiting Call).

- **Queue capacity.** *capacity* counts only Calls waiting in the Queue (Calls that are
  *Queued*). Calls that are *Alerting* or *Connected* do not count. The Queue is full
  when the number of Calls in its *calls* equals its *capacity*.
  - A *capacity* of zero means no Call ever waits: each Call is routed or Blocked on
    arrival. This matches Erlang B (§10).
  - An unlimited *capacity* means no Call is ever Blocked. This matches Erlang C and
    Erlang A (§10).
- **On arrival.** If an Agent is available, the Contact Center routes the Call (CC
  Routed Call). Otherwise, if the Queue is not full, it queues the Call (CC Queued
  Call). Otherwise, it blocks the Call (CC Blocked Call). A full Queue is the only
  reason a Call is Blocked.
- **Agent selection: longest idle.** When more than one Agent is available for an
  arriving Call, the Contact Center routes it to the Agent who has been *Ready* the
  longest, that is, the Agent whose most recent entry into *Ready* is earliest.
- **Call selection: FIFO.** When an Agent becomes available and Calls are waiting, the
  Contact Center routes the Call that has waited the longest, that is, the Call with the
  earliest *arrivedAt*. An Agent becomes available by entering *Ready* while
  joined to the Queue: by Agent Joined Queue, Agent Became Ready, or Agent Completed
  Wrap-Up.

**Notes**:

- Only one of the two selection rules applies at any moment. Because routing is
  instant, Calls wait only when no Agent is available, and Agents wait in *Ready* only
  when no Calls are waiting.
- Longest idle does not change aggregate metrics when Agents are identical. It does
  change per-Agent metrics (Occupancy, Utilization), because it spreads Calls evenly
  across Agents.

### 6.2. Staffing Policy

The Staffing Policy decides when each Agent works and is available. A Scenario defines a
schedule for each Agent (§8.5), which the Staffing Policy implements. Each Agent has one
shift and may have zero or more breaks. The schedule produces these Agent Events:

- At the *scheduledShiftStart*: Agent Logged In, then Agent Joined Queue.
- When a break becomes due: Agent Became Not Ready if the Agent is *Ready*; otherwise
  Agent Requested Not Ready (the break then starts when the Agent finishes Wrap-up).
- When a break ends: Agent Became Ready.
- At the *scheduledShiftEnd*: Shift Ended. When the Agent is released (see Shift
  End below): Agent Left Queue for each Queue the Agent has joined, then Agent Logged
  Out as soon as the Agent is *Inactive*.

**Breaks**

A break has a *scheduledStart*, a *duration*, and an *earlyStartAllowance* (§8.5). It
becomes *due* at its *scheduledStart* minus its *earlyStartAllowance*. A break is a
flexible window, not a fixed time slot. These rules govern it:

- **STF-1. A Ready Agent starts the break when it is due.** The break starts at once.
  This can be up to *earlyStartAllowance* before the *scheduledStart*. With an allowance
  of zero, a *Ready* Agent starts the break at the *scheduledStart*.
- **STF-2. A working Agent starts the break after Wrap-up.** An Agent who is
  *Alerting*, *Busy*, or in *Wrap-up* when the break is due finishes the Call-related
  activity first. The break starts when Wrap-up ends, even if Calls are waiting, so it
  can start after the *scheduledStart*. In other words, an Agent who is not *Ready* when
  the break becomes due starts it at the first moment they would otherwise become
  *Ready*.
- **STF-3. A break lasts its full duration.** The duration is measured from when the
  break actually starts. A late start does not shorten it, and an early start does not
  lengthen it. The Agent is *Not Ready* for the whole break.
- **STF-4. One break at a time.** If another break becomes due while one is pending or
  in progress, it waits. When the break in progress ends, a waiting break starts at
  once: the Agent stays *Not Ready* between the two breaks, so no waiting Call is
  routed to the Agent.
- **STF-5. A break not started by the end of the shift is not taken.**

**Shift End**

Shift Ended occurs at the Agent’s *scheduledShiftEnd*, which is not
later than the *scheduledClosing* (§8.1). The Staffing Policy then *releases* the Agent:
Agent Left Queue for each Queue, then Agent Logged Out once the Agent is *Inactive*.
These rules govern when the Agent is released:

- **STF-6. Work in hand is finished.** The end of the shift never interrupts a Call.
  An Agent who is *Alerting*, *Busy*, or in *Wrap-up* finishes the Call and Wrap-up
  before logging out.
- **STF-7. A shift that ends before closing releases the Agent at once** if the Agent is
  *Ready* or *Not Ready*. An Agent on a break has the break cut short. An Agent who is
  *Alerting*, *Busy*, or in *Wrap-up* stops receiving new Calls at once, finishes the
  Call, and then logs out. Calls may still be waiting; the Scenario is responsible for
  the staffing. (The termination rule in 8.5, Note 3, keeps such Calls from waiting
  forever.)
- **STF-8. A shift that ends at closing keeps the Agent until the Queue is empty.**
  (The *scheduledShiftEnd* equals the *scheduledClosing*.) The Agent stays joined to the
  Queue, so the planned staffing at closing is not reduced, and a break in progress runs
  to its end, so the Agent gets the full break. The Agent is released at the first moment
  when no Calls are waiting and the Agent is not *Alerting*, *Busy*, or in Wrap-up. An
  Agent on a break is released at once when the Queue becomes empty, and the break is cut
  short.
- **STF-9. Calls waiting at closing keep Agents working.** If Calls are waiting when an
  Agent finishes Wrap-up or a break, the Agent goes *Ready* and is routed the next Call.
  After closing no Calls arrive, so the Queue only shrinks. A Scenario that obeys the
  termination rule (§8.5, Note 3) therefore always drains, and every Agent still working
  is eventually released.
- **STF-10. Overtime counts as logged-in time.** The time between Shift Ended and
  Agent Logged Out is the Agent’s overtime, and it counts as logged-in time for
  Utilization.

A *Ready* Agent who is still joined can exist only when the Queue is empty, so a *Ready*
Agent at closing is released at once.

**Notes**:

- The schedule is the canonical form of staffing. An Agent count per Interval, such as
  an Erlang-based staffing curve, does not say which Agents leave or when, so it is not
  a Scenario parameter. A client, such as the staffing planner, converts a count into
  Agent schedules before it submits the Scenario (§1.2).

## 7. Event Ordering

Several Events can fall at the same instant of Simulation Time. Many do, because the
model has zero-length activities (for example, a zero Alert Time) and because the
Staffing Policy schedules Events on the same minute as Calls arrive. The order in which
they are processed changes what happens, so the model fixes it. The rules below are
model rules (§8.7): they have one option and are not Parameters.

### 7.1. Processing Order

- **ORD-1. One at a time, in a recorded order.** The simulator processes Events one at
  a time. The Event History records them in processing order, and each Event carries a
  *sequence number* that is unique within the Replication and increases with
  processing order. Events at the same instant are therefore always distinguishable
  and ordered, so a query can reconstruct the order.
- **ORD-2. Classes decide the order.** Events pending at the same instant are processed
  by class, lowest number first. A new Event that falls at the current instant, such
  as the Agent Answered Call that follows a zero-length Alert Time, joins the pending
  Events and is processed in its class order. When it belongs to a lower-numbered class
  than the Event just processed, it comes next.

  | Class | Events | Why here |
  |---|---|---|
  | 1 | Caller Released Call (end of Talk Time) | A Call that ends now frees its Agent before anything else uses the Agent. |
  | 2 | Agent Answered Call | The end of Alert Time. |
  | 3 | Agent Completed Wrap-Up | The Agent comes out of the Call. |
  | 4 | Staffing Events, in this order: Agent Became Ready (end of a break); Agent Logged In and Agent Joined Queue (start of shift); Agent Became Not Ready or Agent Requested Not Ready (a break becomes due); Shift Ended and the release of the Agent that follows it | The schedule takes effect after the Agents’ Call activity at this instant is settled, and before any waiting Call is routed. |
  | 5 | Routing (see ORD-3) | Calls that are waiting meet the Agents that are available. |
  | 6 | Caller Released Call by abandonment (*patience* elapsed) | A Caller who could be routed at this instant is routed instead of abandoning. |
  | 7 | CC Received Call and what follows it (CC Routed Call, CC Queued Call, or CC Blocked Call) | A new Call goes behind everything else that happens at this instant. |

- **ORD-3. Routing waits until the instant has settled.** Becoming available does not
  route a Call at once. An Agent becomes available by entering *Ready* while joined to
  the Queue, and the Contact Center looks for a pairing as a Class 5 step. It pairs
  waiting Calls with available Agents by the Queueing Policy (§6.1): the longest-waiting
  Call first, to the Agent who has been *Ready* longest. It repeats until no Call or no
  available Agent is left. This has two effects:
  - An Agent is not offered a Call in the gap between two Events that belong together.
    For example, an Agent whose Agent Joined Queue and break falling due coincide
    never becomes available: Agent Became Not Ready follows Agent Joined Queue with
    no CC Routed Call between. For the same reason, an Agent whose Wrap-up ends at the
    instant the break falls due goes on the break (STF-2) rather than taking a waiting
    Call.
  - A waiting Call that could be routed at this instant is routed before its Caller can
    abandon (Class 6).
  A CC Received Call is the exception. It is routed or queued as soon as it is
  processed, with the Agents available at that point (§6.1).
- **ORD-4. Ties within a class.** Two Events in the same class at the same instant are
  processed by Agent *identity* (ascending) when they are Agent Events, and otherwise
  by the order in which the Calls arrived (the Call’s position in the CC Received Call
  sequence). When two Agents have been *Ready* for exactly the same time, the Agent with
  the lower *identity* is chosen (§6.1). The tiebreaks use identity and arrival order,
  never a random draw, so SIM-1 holds.
- **ORD-5. Closing is not an arrival.** Calls arrive in the half-open window from
  *scheduledOpening* up to, but not including, *scheduledClosing* (§8.1). An Agent
  whose *scheduledShiftEnd* is at an instant has left (STF-7) or is finishing the Call
  in hand (STF-8) before any Call arrives at that instant. An Agent whose shift starts
  at an instant is available to a Call that arrives at that instant (Class 4 before
  Class 7).

### 7.2. Stale Events

A scheduled Event can be made void by something that happens first. The model does not
record such an Event, because an Event in the Event History must mark a real change of
State (§4).

- **ORD-6. A void Event is cancelled, not recorded.** When a change of State removes
  the condition an Event depends on, the pending Event is cancelled. The cases are:
  - A Call’s abandonment, when the Call is routed first (it leaves the Queue; see
    5.2.2).
  - A break that has not started when the shift ends (STF-5), and a request to go *Not
    Ready* that has not taken effect (AGT-7).
  - The end of a break that the end of the shift cut short (STF-7 and STF-8).

  A cancelled Event is not a failed Event. It leaves no trace in the Event History,
  and it never affects Measurements.

## 8. Parameters

This section lists the parameters that make up a Scenario (§3.1). Together they are
complete: nothing else affects what happens in a Replication except the random values.
How a Scenario is encoded or submitted is an interface concern (§1.2).

### 8.1. Time Frame

| Parameter | Meaning |
|---|---|
| *scheduledOpening* | The time of day at which the Contact Center opens, with no date and no time zone. It is also the start of the first Interval. |
| *intervalLength* | The length of each Interval, such as 15 or 30 minutes. |
| *intervalCount* | The number of Intervals in the open period. |

The *scheduledClosing* is the *scheduledOpening* plus *intervalCount* ×
*intervalLength*. No Calls arrive after it. The *scheduledClosing* may fall after
midnight (an overnight Day, such as 22:00 to 06:00).

The open period, *intervalCount* × *intervalLength*, is at most 24 hours. Every
scheduled time in the Scenario (§8.5) is a time of day. Within a Day it denotes the first
such time at or after *scheduledOpening*, so 02:00 in a Day that opens at 22:00 is after
midnight. The *offset* of a point in time is its elapsed time since *scheduledOpening*.
For *scheduledShiftEnd* and *scheduledClosing*, an offset of zero is read as 24 hours. The
Scenario carries no date, so an Ensemble is not tied to a calendar day.

The *intervalLength* is a parameter, not only a reporting choice, because the arrival
rate is constant within an Interval (§8.2).

**Notes:**

- The point in Simulation Time when a Replication ends can vary, due to the need to
  drain the queue (§6.2) after *scheduledClosing*.
- Daylight-saving changes are out of scope: Simulation Time runs continuously, with no
  adjustment for them. To model a day on which the clocks change, the client shifts the
  *callVolume* curve instead (for example, so that volume starts to rise at 7:00 or 9:00
  rather than 8:00).
- A Day longer than 24 hours is out of scope.
- A Contact Center that is open 24 hours a day, seven days a week, is out of scope: the
  model has a *scheduledClosing* and a drain (§6.2), and a Replication starts empty
  (§11).
- The drain can run past 24 hours from *scheduledOpening*. A time of day then repeats, so
  the offset, not the time of day, identifies a point in time unambiguously.

### 8.2. Demand

| Parameter | Meaning |
|---|---|
| *callVolume* (per Queue) | The expected number of Calls in each Interval: one non-negative value per Interval, *intervalCount* values in all. |

Calls arrive in a Poisson process whose rate is constant within each Interval. For
Interval *i*, the rate is *callVolume*[*i*] / *intervalLength*. The value is an
expected count, so the observed Call Volume (an output, 2.1) varies between
Replications. Expressing input as a count per Interval makes it directly comparable to
the Call Volume that live contact centers report. For a given seed, the arrival times
depend only on the time frame (§8.1) and *callVolume* (SIM-2).

### 8.3. Caller Behavior

| Parameter | Meaning |
|---|---|
| *patienceDistribution* (per Queue) | The distribution from which each Caller’s *patience* is sampled when the Call arrives (§5.1.1). It may be unlimited. |

*patience* is a Caller Attribute, but its distribution belongs to the Queue (§5.2.2).
Caller patience usually differs by call type, so this keeps the model ready for
multiple Queues.

### 8.4. Queue

| Parameter | Meaning |
|---|---|
| *identity* | The Queue’s unique identifier. |
| *capacity* | A whole number (zero or more) or unlimited (§5.2.2, §10). |
| *alertTimeDistribution* | The distribution of *Call.prescribedAlertTime*. |
| *complexityDistribution* | The distribution of *Call.complexity*. |
| *wrapUpTimeDistribution* | The distribution of *Call.requiredWrapUpTime*. |

### 8.5. Agents

| Parameter | Meaning |
|---|---|
| *identity* | The Agent’s unique identifier. It also sets the order of simultaneous Agent Events (§7). |
| *skill* | How fast the Agent handles Calls compared with a baseline Agent: a number greater than zero (§5.1.3.2). 1.0 is the baseline. |
| *queues* | The Queues the Agent joins at login. |
| *scheduledShiftStart* | When the Agent’s shift starts. It is not earlier than the *scheduledOpening*. |
| *scheduledShiftEnd* | When the Agent’s shift ends. It is later than the *scheduledShiftStart* and not later than the *scheduledClosing*. (See Note 1) |
| *breaks* | A list of breaks. The list may be empty.<br/>Each break has a *scheduledStart*, a *duration*, and an *earlyStartAllowance* (See Note 2) |

**Notes:**

1. If *scheduledShiftEnd* is the same as *scheduledClosing*, the Agent stays joined until
   the Queue is empty (§6.2).
2. The *scheduledStart* and *duration* lie within the shift, breaks do not overlap, and
   *scheduledStart* minus *earlyStartAllowance* is not before the *scheduledShiftStart*.
   The Agent may start the break later than *scheduledStart* (§6.2). If
   *earlyStartAllowance* is zero, the break may not start early.
3. **Termination rule.** Every Replication must end. A Call can wait forever only if
   its Caller never abandons (*patience* unlimited, 8.3) and no Agent will ever serve
   it. A Scenario is therefore invalid unless, for each Queue whose
   *patienceDistribution* can give unlimited *patience*, at least one Agent who joins
   that Queue has a *scheduledShiftEnd* equal to *scheduledClosing*. Such an Agent stays
   until the Queue is empty (STF-8), so the drain finishes. With bounded *patience*
   every Caller eventually abandons, so the rule does not apply. The distributions of
   *prescribedAlertTime*, *complexity*, and *requiredWrapUpTime* must also give finite values. The simulator
   rejects an invalid Scenario before the first Replication runs.

The Scenario lists every Agent in the Contact Center’s *agents* (§5.1.2). The Staffing
Policy turns these values into Agent Events (§6.2).

### 8.6. Distributions

Each distribution parameter names a family and its values. The MVP supports these
families:

| Family | Values | Allowed for |
|---|---|---|
| Constant | the value (zero or more) | all |
| Exponential | the mean | all |
| Lognormal | the mean and the standard deviation (See Note 1) | all |
| Unlimited | none | *patience* only |

**Notes:**

1. Lognormal is described by its mean and standard deviation, not by the parameters of
   the underlying normal distribution, so its values can be compared directly with
   measured AHT.

These families cover the validation runs (§10): constant zero for *prescribedAlertTime*
and *requiredWrapUpTime*, exponential for *complexity* and *patience*, and unlimited
*patience*. Every Agent has *skill* 1.0 in the validation runs, so *requiredTalkTime*
numerically equals *complexity*. Other families are added only when a need comes up.

### 8.7. Not Part of the Scenario

These values are needed to execute or measure a simulation, but they do not change what
happens in a Replication, so they are not Scenario parameters:

- **Execution settings** - The number of Replications, which belongs to the Ensemble,
  and the random seed, which belongs to the Replication (§3.3).
- **Measurement settings** - The Service Level Threshold, the Service Level Target,
  and the Intervals used to compare with queueing theory in validation runs
  (§10). Metrics are computed from the Scenario and the Event History (§9), so these can change after a Replication without running it again.
- **Model rules** - Rules with only one option in the MVP: the Poisson arrival process (§8.2), FIFO Call selection and longest-idle Agent selection (§6.1), and the order of
  simultaneous Events (§7). A rule becomes a parameter when a second option is
  supported.

## 9. Metrics

This section defines how the simulator's results are measured. The concepts, which are independent of any particular Metric, are explained (§9.1, §9.2). The Baseline Metrics, which make the concepts concrete, are defined (§9.3). How a user adds Custom Metrics is explained (§9.4).

### 9.1. Concepts

Every Metric is computed from the Scenario, the Event History, and the measurement settings (§8.7), and from nothing else.

| Concept | Definition | Example |
|---|---|---|
| **Duration** | The time between two Events in the Event History, for one Call or one Agent. Not a Metric. | Wait Time of Call 17: CC Received Call to Agent Answered Call |
| **Period** | A window of Simulation Time over which a Metric is measured. It is chosen when results are measured, not in the Scenario. | 3:00–3:30 PM; the Day |
| **Metric** | A named rule that yields a value from one Replication's Event History over a Period. | ASA |
| **Measurement** | The value of a Metric for one Replication and one Period. May be *undefined*. | ASA = 4.3 minutes for Interval 3 of Replication 5 |
| **Ensemble Summary** | A statistical summary of the Measurements of one Metric and Period across the Replications of an Ensemble. | The spread of Interval 3's ASA across 30 Replications |

The chain is: Event History → Durations and counts → Measurements → Ensemble Summary. The Measurements of one Replication are its *Replication Measurements*.

**How the concepts attach to the framework (§3).**

| Framework level | What it yields for each Metric and Period |
|---|---|
| Replication | One Measurement, computed from its Event History |
| Ensemble | One Ensemble Summary, over the Replication Measurements |
| Experiment | Nothing new: one Ensemble Summary per Scenario, so Scenarios can be compared |

```mermaid
---
  config:
    class:
      hideEmptyMembersBox: true
---
classDiagram
    direction LR
    Metric <|-- `Baseline Metric`
    Metric <|-- `Custom Metric`
    Metric "1" -- "0..*" Measurement : measured as
    Period "1" -- "0..*" Measurement : over
    Replication "1" -- "0..*" Measurement : yields
    Replication "1" *-- "1" `Event History` : records
    Ensemble "1" *-- "1..*" Replication
    Ensemble "1" *-- "0..*" `Ensemble Summary` : yields
    `Ensemble Summary` "1" o-- "1..*" Measurement : summarizes defined
```

*Figure 9.1. The metrics concepts and how they relate. A Measurement is identified by its Replication, Metric, and Period together. An Ensemble Summary summarizes only the defined Measurements.*

Two constraints are not visible in the diagram:

- There is exactly one Measurement for each combination of Replication, Metric, and Period.
- All the Measurements in an Ensemble Summary share one Ensemble, one Metric, and one Period, and together these identify the Summary.

**Undefined Measurements.** A Measurement is *undefined* when its Metric's denominator is zero (for example, ASA over a Period with no Completed Calls). An undefined Measurement is not zero, and it is not 100%. An Ensemble Summary uses only the defined Measurements and never imputes a value for an undefined one. Which statistics a Summary reports (for example, mean, standard deviation, confidence interval, count of defined Measurements) is a design concern (§1.2), not part of the model.

### 9.2. Periods

A Period (§9.1) belongs to measurement, not to the Scenario: choosing one changes no Replication, so it can be changed after the Replication is run (§3.2).

- The window of each Scenario Interval (§8) is a Period. The **Day** is the open period, from *scheduledOpening* to *scheduledClosing*.
- Any other window is also a Period, such as a lunch hour or a window that extends past closing.
- A Period carries no tiling guarantee. Periods may overlap or leave gaps. When a user's Periods do tile a larger Period, the counts add up across them, but that is a consequence of the user's choice, not a rule of the model.

Two rules say what falls inside a Period:

- **Calls of a Period** are the Calls whose *arrivedAt* is in the Period, regardless of when they are answered, released, or wrapped up. A single anchor keeps every Call-based Metric describing the same set of Calls, and it is the only rule that covers Abandoned and Blocked Calls, which have no *answeredAt*. Consequence: a Measurement is not final until all the Calls of its Period have ended, which may be after the Period ends.
- **Time within a Period** is the part of a span of Simulation Time that overlaps the Period. A span that crosses a Period boundary is clipped, so each Period gets only its own part.

Consequence of the Day definition: work done after *scheduledClosing* (the drain, 6.2) lies outside the Day, so the Day's time-based Measurements exclude it. Calls that arrived before closing but finish during the drain still count in the Day's Call-based Measurements. A user who wants drain-time work in a time-based Measurement can define a Period that extends past closing.

Periods are specified independently of Intervals, but the examples in this section use Intervals as Periods.

#### 9.2.1. Running example

The figures in this section use one small example. The values are made up for illustration.

- *intervalLength* = 15 minutes. Interval *n* = 09:00 to 09:15, Interval *n+1* = 09:15 to 09:30. Each is used as a Period.
- Queue *capacity* = 2.
- *Service Level Threshold* = 3 minutes (illustrative; real thresholds are seconds).
- Two Agents, A and B, both logged in at 09:00. A joins the Queue at 09:00. B joins at 09:04 and starts a 16-minute break at the same instant, so B is *Not Ready* from 09:04 to 09:20.
- Five Calls arrive in Interval *n*:

| Call | Arrival | Path |
|---|---|---|
| 1 | 09:02 | A is *Ready*, so the Call is routed on arrival. Completed. |
| 2 | 09:05 | No Agent is available. Queued until A finishes Wrap-up at 09:08. Completed. |
| 3 | 09:10 | Queued until A finishes Wrap-up at 09:17. Completed. |
| 4 | 09:12 | Queued behind Call 3, abandons at 09:14. Abandoned. |
| 5 | 09:13 | Two Calls are already waiting, so the Queue is full. Blocked. |

```mermaid
gantt
    title Calls arriving in Interval n (09:00-09:15)
    dateFormat HH:mm
    axisFormat %H:%M

    section Periods
    Interval n           :active, in, 09:00, 15m
    Interval n+1         :in1, 09:15, 15m

    section Call 1 (Completed)
    Alerting             :active, c1a, 09:02, 1m
    Talk                 :crit, c1t, 09:03, 4m
    Wrap-up              :c1w, 09:07, 1m

    section Call 2 (Completed)
    Queued               :done, c2q, 09:05, 3m
    Alerting             :active, c2a, 09:08, 1m
    Talk                 :crit, c2t, 09:09, 7m
    Wrap-up              :c2w, 09:16, 1m

    section Call 3 (Completed, ends in n+1)
    Queued               :done, c3q, 09:10, 7m
    Alerting             :active, c3a, 09:17, 1m
    Talk                 :crit, c3t, 09:18, 6m
    Wrap-up              :c3w, 09:24, 2m

    section Call 4 (Abandoned)
    Queued, then abandons :done, c4q, 09:12, 2m

    section Call 5 (Blocked)
    Blocked on arrival   :milestone, c5b, 09:13, 0m
```

*Figure 9.2. The five Calls. Grey is Queued, blue is Alerting, red is Talk, and the default color is Wrap-up. All five Calls belong to Interval n because each arrives in it, so Interval n is not final until Call 3's Wrap-up ends at 09:26.*

### 9.3. Baseline Metrics

A **Baseline Metric** is a Metric that is generally standard within the industry and is
therefore included in the domain model. A Custom Metric (§9.4) is any other Metric. Both are instances of
the same concept: a rule that yields a Measurement.

**Notes:**
- The simulator is expected to support Baseline Metrics out of the box. This is not a
  requirement of the domain model, since it is a design consideration.

#### 9.3.1. Call-based Baseline Metrics

These Metrics use the Calls of the Period (§9.2), grouped by *disposition*. Every answered Call is Completed, so "answered" and "Completed" are interchangeable here. A Day Measurement pools the Day's Calls and is not an average of Interval Measurements.

The following table lists the definitions of relevant Durations.

| Duration | From Event | To Event | Applies to |
|---|---|---|---|
| Wait Time | CC Received Call | Agent Answered Call (Completed) or Caller Released Call (Abandoned) | Completed and Abandoned Calls |
| Talk Time | Agent Answered Call | Caller Released Call | Completed Calls |
| Wrap-up Time | Caller Released Call | Agent Completed Wrap-Up | Completed Calls |
| Handle Time | Agent Answered Call | Agent Completed Wrap-Up | Completed Calls (Talk Time plus Wrap-up Time) |

The following table lists the Call-based Baseline Metrics.

| Metric | Definition | Undefined when |
|---|---|---|
| **Call Volume** | Number of Calls | never (zero is a valid count) |
| **AHT** (Average Handle Time) | Mean Handle Time of Completed Calls | no Completed Calls |
| **ASA** (Average Speed of Answer) | Mean Wait Time of Completed Calls | no Completed Calls |
| **Service Level** | Completed Calls with Wait Time at or below the Service Level Threshold, divided by Completed plus Abandoned Calls | Completed plus Abandoned is zero |
| **Abandonment Rate** | Abandoned Calls divided by Completed plus Abandoned Calls | Completed plus Abandoned is zero |
| **Block Rate** | Blocked Calls divided by Call Volume | Call Volume is zero |

**Notes:**

- **Service Level.** The threshold is a measurement setting (§8.7). Wait Time runs to *answeredAt*, so Alert Time counts against the threshold. Abandoned Calls, including short abandons, count in the denominator and never in the numerator. This is the definition Erlang A predicts (§10). Blocked Calls are excluded.
- **Rates.** Service Level and Abandonment Rate share a denominator, and Blocked Calls appear only in Block Rate, so no Call is double-counted.
- **ASA.** It excludes Abandoned Calls. Their Wait Time exists but belongs to no Baseline Metric. A user can define one (§9.4).

```mermaid
flowchart TD
    ALL["Calls of Interval n<br/><b>Call Volume = 5</b>"]
    ALL --> BLK["Blocked: 1<br/>(Call 5)"]
    ALL --> NB["Not Blocked: 4"]

    BLK --> BR["<b>Block Rate</b><br/>Blocked / Call Volume<br/>1 / 5 = 20%"]

    NB --> AB["Abandoned: 1<br/>(Call 4, Wait Time 2 min,<br/>not used by any Baseline Metric)"]
    NB --> ANS["Completed: 3<br/>(Calls 1, 2, 3)"]

    AB --> AR["<b>Abandonment Rate</b><br/>Abandoned / (Completed + Abandoned)<br/>1 / 4 = 25%"]

    ANS --> AHT["<b>AHT</b><br/>mean Handle Time<br/>(5 + 8 + 8) / 3 = 7.0 min"]
    ANS --> ASA["<b>ASA</b><br/>mean Wait Time<br/>(1 + 4 + 8) / 3 = 4.3 min"]
    ANS --> WIN["Completed within 3 min: 1<br/>(Call 1)"]

    WIN --> SL["<b>Service Level</b><br/>within threshold / (Completed + Abandoned)<br/>1 / (3 + 1) = 25%<br/>Blocked excluded"]
    AB --> SL
```

*Figure 9.3. Which Calls feed which Call-based Baseline Metric, for Interval n.*

| Metric | Numerator | Denominator | Calls included |
|---|---|---|---|
| Call Volume | count | not applicable | all |
| Block Rate | Blocked | all | all |
| Abandonment Rate | Abandoned | Completed + Abandoned | all except Blocked |
| AHT | sum of Handle Time | Completed | Completed |
| ASA | sum of Wait Time | Completed | Completed |
| Service Level | Completed within threshold | Completed + Abandoned | all except Blocked |

#### 9.3.2. Time-based Baseline Metrics

These Metrics are based on time, not Calls. Agent time is pooled across all Agents and clipped to the Period (§9.2).

**Agent time quantities.** These are Durations summed over a Period, not Metrics.

- **On-Call Time** - time in *Alerting*, *Busy*, or *Wrap-up*.
- **Available Time** - On-Call Time plus time in *Ready*.
- **Logged-In Time** - Available Time plus time in *Not Ready* and *Inactive* while *Logged In*, from Agent Logged In to Agent Logged Out. It includes overtime inside the Period (the time after Shift Ended).

**Metrics.**

| Metric | Definition | Undefined when |
|---|---|---|
| **Occupancy** | On-Call Time divided by Available Time | Available Time is zero |
| **Utilization** | On-Call Time divided by Logged-In Time | Logged-In Time is zero |
| **Average Queue Length** | Time-weighted mean number of *Queued* Calls over the Period | never |
| **Maximum Queue Length** | Largest number of *Queued* Calls at any instant in the Period | never |

**Notes:**

- *Alerting* counts as On-Call Time because an *Alerting* Agent cannot take another Call. An *Alerting* Call is not *Queued*, so it never counts toward Queue Length.
- The industry uses "Occupancy" and "Utilization" inconsistently. These definitions are the model's own.
- Per-Agent Occupancy and Utilization are deferred (§11).

**Clipping.** Agent A's *Busy* time for Call 2 runs from 09:09 to 09:16. The Period boundary at 09:15 splits it: six minutes count toward Interval *n* and one minute toward Interval *n+1*.

```mermaid
gantt
    title Agent activityState over two Periods
    dateFormat HH:mm
    axisFormat %H:%M

    section Periods
    Interval n           :active, in, 09:00, 15m
    Interval n+1         :in1, 09:15, 15m

    section Agent A
    Ready                :done, a1, 09:00, 2m
    Alerting             :active, a2, 09:02, 1m
    Busy (Call 1)        :crit, a3, 09:03, 4m
    Wrap-up              :a4, 09:07, 1m
    Alerting             :active, a5, 09:08, 1m
    Busy (Call 2, in n)  :crit, a6, 09:09, 6m
    Busy (Call 2, in n+1, clipped) :crit, a6b, 09:15, 1m
    Wrap-up              :a7, 09:16, 1m
    Alerting             :active, a8, 09:17, 1m
    Busy (Call 3)        :crit, a9, 09:18, 6m
    Wrap-up              :a10, 09:24, 2m
    Ready                :done, a11, 09:26, 4m

    section Agent B
    Inactive             :b1, 09:00, 4m
    Not Ready (break)    :b2, 09:04, 16m
    Ready                :done, b3, 09:20, 10m
```

*Figure 9.4. Agent time in each activityState. Grey is Ready, blue is Alerting, red is Busy, and the default color is Wrap-up, Not Ready, or Inactive (the label names the state). The Busy time for Call 2 is split at the Period boundary.*

**Minutes in each state, pooled across Agents.**

| State | Interval *n* | Interval *n+1* |
|---|---|---|
| Ready | 2 (A) | 14 (A 4, B 10) |
| Alerting | 2 (A) | 1 (A) |
| Busy | 10 (A) | 7 (A) |
| Wrap-up | 1 (A) | 3 (A) |
| Not Ready | 11 (B) | 5 (B) |
| Inactive | 4 (B) | 0 |
| **Total** | **30** | **30** |

```mermaid
flowchart LR
    subgraph NUM["Numerator of both: On-Call Time = 13 min"]
        AL["Alerting 2"]
        BU["Busy 10"]
        WR["Wrap-up 1"]
    end
    subgraph OCCD["Added for Occupancy: Ready = 2 min<br/>(Available Time = 15 min)"]
        RD["Ready 2"]
    end
    subgraph UTILD["Added for Utilization:<br/>(Logged-In Time = 30 min)"]
        NR["Not Ready 11"]
        IN["Inactive 4"]
    end

    NUM --> OCC["<b>Occupancy</b><br/>13 / (13 + 2) = 13 / 15 = 86.7%"]
    OCCD --> OCC
    NUM --> UTIL["<b>Utilization</b><br/>13 / (13 + 2 + 11 + 4) = 13 / 30 = 43.3%"]
    OCCD --> UTIL
    UTILD --> UTIL
```

*Figure 9.5. What counts in each denominator, for Interval n, pooled across both Agents.*

| | Interval *n* | Interval *n+1* |
|---|---|---|
| On-Call Time (Alerting + Busy + Wrap-up) | 13 | 11 |
| Available Time (On-Call Time + Ready) | 15 | 25 |
| **Occupancy** | **86.7%** | **44.0%** |
| Logged-In Time (Available Time + Not Ready + Inactive) | 30 | 30 |
| **Utilization** | **43.3%** | **36.7%** |

A Day Measurement pools total time over total time across all Agents and Intervals.

**Queue Length.** Queue Length is the number of *Queued* Calls at an instant. For Interval *n*:

| Time | Queued Calls | Minutes |
|---|---|---|
| 09:00 to 09:05 | 0 | 5 |
| 09:05 to 09:08 | 1 (Call 2) | 3 |
| 09:08 to 09:10 | 0 | 2 |
| 09:10 to 09:12 | 1 (Call 3) | 2 |
| 09:12 to 09:14 | 2 (Calls 3, 4) | 2 |
| 09:14 to 09:15 | 1 (Call 3) | 1 |

- **Average Queue Length** = (0·5 + 1·3 + 0·2 + 1·2 + 2·2 + 1·1) / 15 = 10 / 15 ≈ **0.67**
- **Maximum Queue Length** = **2**

### 9.4. Custom Metrics

A user may define a Metric other than the Baseline Metrics, such as:

- a different Service Level Threshold;
- a Service Level that excludes short abandons or counts Blocked Calls;
- a Wait Time statistic over Abandoned Calls;
- a Metric over a Period that extends past closing.

A Custom Metric is a rule over the Scenario, the Event History, and a Period. It needs no new Entities, Events, or Attributes, because every State change that a Metric might depend on is caused by an Event (§4), so every such Metric is computable from the Event History. It yields Measurements and Ensemble Summaries exactly as a Baseline Metric does (§9.1).

**Naming.** A parameter is named for what it configures (*callVolume*, *complexityDistribution*), and a Metric keeps its own name, so no Metric reuses a parameter's name. AHT includes Wrap-up Time, so it is not the mean of the *complexityDistribution*.

## 10. Validation (Erlang formulas, steady state, middle Intervals)

This section covers concepts from queueing theory, a mathematical discipline that
studies the behavior of queueing models. The terms defined here relate to the well-known
mathematical formulas that describe the behavior of specific queueing models.

The simulator does not use these formulas. However, they are useful for validation:
under matching assumptions, the simulation’s results should agree with the formula’s
predictions. For example, with Poisson arrivals, an unbounded Queue, no abandonment,
zero Alert Time, zero Wrap-up Time, exponential *complexity*, and the same *skill* for every Agent, simulated results should
match Erlang C. Erlang A additionally requires exponential Caller *patience*. Because
the formulas describe steady state, the comparison uses the middle Intervals of a long
run (§8.7).

Zero Alert Time and zero Wrap-up Time are needed for an exact match for two reasons.
First, the formulas assume an exponential Service Time, and a sum of Alert Time, Talk
Time, and Wrap-up Time is not exponential even when each part is. Second, the formulas
measure waiting until service starts (routing, the *alertedAt*), while Wait Time
runs until the *answeredAt*; the two agree only when Alert Time is zero.

- **Arrival Rate (λ)** - The average number of Calls arriving per unit of time.
- **Poisson Arrival Process** - An arrival pattern in which Calls (a) arrive
  independently at a constant average rate and (b) the times between arrivals are
  exponentially distributed. Most analytic models assume it.
- **Service Time (1/μ)** - The average time a server spends on one customer. In this
  model, an Agent is occupied by a Call from *alertedAt* to
  *wrapUpEndedAt*, so Service Time is the mean of Alert Time plus Handle Time. It
  equals AHT only when Alert Time is zero.
- **Servers (N)** - The number of parallel servers. In this model, that is the number
  of Agents handling Calls.
- **Erlang** - The unit of traffic intensity. One Erlang is one server kept
  continuously busy.
- **Offered Load (A)** - The traffic demand in Erlangs: A = λ × (1/μ). For example,
  120 Calls per hour with a 5-minute Service Time is 10 Erlangs.
- **Server Utilization (ρ)** - The fraction of server capacity in use: ρ = A / N. In
  steady state, it corresponds to the contact-center Occupancy metric, because both
  count *Alerting* time as occupied.
- **Erlang B** - A formula for the probability that a Call is blocked when there is no
  Queue (blocked Calls are lost). This corresponds to a Queue with a capacity of zero.
- **Erlang C** - A formula for the probability that a Call must wait, and for its
  expected Wait Time. It assumes an unbounded Queue and no abandonment (M/M/N).
- **Erlang A** - An extension of Erlang C that adds abandonment, assuming exponentially
  distributed Caller patience (M/M/N+M).

## 11. Minimum Viable Product

There is only one Queue. (Therefore, an Agent joins only one Queue.)

An Agent goes *Not Ready* only for a scheduled break (§6.2).

A Call’s *prescribedAlertTime*, *complexity*, and *requiredWrapUpTime*, and the Caller’s *patience*, are
sampled independently of each other.

An Agent’s *skill* affects only *requiredTalkTime*, through the Call’s *complexity*
(§5.2.1.2). It does not affect *prescribedAlertTime* or *requiredWrapUpTime*, and it
does not change during a Replication.

All breaks are mandatory. The model does not support discretionary breaks.

The simulation supports only the Poisson arrival process for Calls.

Each Replication starts with an empty system at *scheduledOpening*: no Agent is logged in,
and no Call is waiting or in progress. There is no warm start (a warm-up period or an
initial state), so a Contact Center that operates around the clock without a closing
(24x7) is not supported. Neither is a Day longer than 24 hours (§8.1).

Per-Agent Occupancy and Utilization are not computed (§9.3.2).

The parameters *patienceDistribution* (§8.3), *alertTimeDistribution*,
*complexityDistribution*, and *wrapUpTimeDistribution* (§8.4) are constant for the whole
day and do not vary by interval.

## 12. Open Questions

- **Break boundaries.** Two breaks that follow each other directly leave no Event
  between them (STF-4): the Agent stays *Not Ready*. The Event History therefore shows
  one continuous *Not Ready* period, and a Metric that needs each break separately
  could not be computed. Is that acceptable, or does the Event catalog need an Event for
  the start and end of a break?
- **Skill beyond *requiredTalkTime*.** *skill* now affects only *requiredTalkTime*. Should it also scale
  Wrap-up Time, or should wrap-up have its own Agent factor?
- **Correlated Call Attributes.** *complexity*, *requiredWrapUpTime*, and *patience* are
  independent (§11). In a real contact center, a harder Call may also need more wrap-up
  work or have a less patient Caller. Should the model allow correlation?
- **Skill by Queue.** An Agent has one *skill*. With more than one Queue, an Agent may be
  faster on some kinds of Call than on others.

## Document Control

**Status values.** *draft*: under active change, not yet reviewed. *baseline*: reviewed and
adequate to build on, but not yet validated by a completed feature; changes are expected and
are made by pull request to `main`. *approved*: validated by a completed feature; changes
follow full semantic versioning. *superseded*: replaced by a later version.

**Version numbers.** Major: a change that invalidates existing specs or implementations.
Minor: an addition that does not. Patch: a clarification or correction with no change in
meaning. Versions before 1.0.0 may include breaking changes in minor releases.

**Release tags.** Each version is tagged `domain-model/<version>` on the merge commit.
To read an earlier version: `git show domain-model/<version>:docs/domain-model.md`.

**Gate to 1.0.0.** Feature 001 (core simulation engine) is complete; its spec, plan, and
implementation are consistent with this document; no open questions remain in Section 12
that affect 001; no model changes were made in the final phase of 001.

### Revision History

| Version | Date       | Status   | Summary                                                                 |
|---------|------------|----------|-------------------------------------------------------------------------|
| 0.1.0   | 2026-12-09 | baseline | First canonical revision. Renamed from domain-model-v3.md; v1 and v2 removed. |
| 0.2.0   | 2026-12-11 | baseline | Simulation Time is a time of day with no date, also expressed as an offset from *scheduledOpening*. A Day is at most 24 hours and may pass midnight. DST, 24x7 operation and warm start are out of scope. |
