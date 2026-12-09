# Implementation Decisions: Contact Center Simulator

**Status: historical and advisory.** This document records design discussions held while
the domain model (domain-model-v3.md) was taking shape. It is a source of implementation
ideas, not a specification. Each entry describes one way to carry out a domain model
rule. Better alternatives are welcome, and an entry may be set aside without being
formally revoked.

How to read it:

- **The domain model governs.** The entries cite the rules they support by ID (AGT-n,
  STF-n, ORD-n, SIM-n). If an entry and a rule disagree, the rule governs. The domain
  model does not refer to this document.
- **Requirement versus mechanism.** Most entries contain a *requirement* (something the
  rules force the implementation to handle) and a *mechanism* (the way the discussion
  chose to handle it). The requirement is durable. The mechanism is one option. For
  example, the requirement behind IMPL-001 is that a request to go *Not Ready* is not
  lost while an Agent finishes a Call. A Boolean flag is one way to meet it.
- **Not in the domain model.** These ideas are not part of the domain model, because they
  do not change what the simulated contact center does or what a metric means (domain
  model 1.3). A design document may take them as input or replace them.
- **Status.** Each entry carries a status that reflects its fit with domain-model-v3.md
  when the entry was last reviewed (2026-12-09):
  - *Current*: consistent with the domain model.
  - *Revised*: updated for a change in the domain model.
  - *Absorbed*: the domain model now states this itself. Kept for the record.
  - *New*: added after the domain model gained the rules it supports.

| ID | Topic | Supports | Status |
|---|---|---|---|
| IMPL-001 | Deferred Not Ready request is held as a flag | AGT-3, STF-2, STF-5 | Current |
| IMPL-002 | Pending shift end is held as a flag | AGT-7, STF-6 to STF-9 | Current |
| IMPL-003 | Release is a sequence of Events | AGT-5, AGT-6, AGT-7, STF-7, STF-8 | Revised |
| IMPL-004 | Release at closing is a rule checked at set moments | STF-8, STF-9, ORD-2 | Revised |
| IMPL-005 | Two status attributes: *sessionState* and *activityState* | AGT-6 | Absorbed |
| IMPL-006 | Queue membership changes are independent of *activityState* | AGT-4, AGT-5 | Revised |
| IMPL-007 | Break timing: due time, start, and end | STF-1 to STF-3 | Current |
| IMPL-008 | Back-to-back breaks do not pass through *Ready* | STF-4 | Current |
| IMPL-009 | A break that has not started is cancelled at shift end | STF-5 | Current |
| IMPL-010 | Random numbers: seeds and independent streams | SIM-1, SIM-2, SIM-3 | Current |
| IMPL-011 | Event processing order | ORD-1 to ORD-5 | New |
| IMPL-012 | Void Events are cancelled when they would fire | ORD-6 | New |

## IMPL-001. Deferred Not Ready request is held as a flag

Supports AGT-3, STF-2, STF-5.

- The Agent has a Boolean attribute *notReadyPending*, “false” by default.
- While the Agent is *Alerting*, *Busy*, or in *Wrap-up*, Agent Requested Not Ready sets
  it to “true” and changes no state.
- When Agent Completed Wrap-Up occurs and the Agent still has Queues, the flag decides
  the next state: “true” goes to *Not Ready* and clears the flag; “false” goes to
  *Ready*. With no Queues the Agent goes to *Inactive* and the flag is cleared.
- Shift Ended sets it to “false” (IMPL-009).
- The flag is consulted only at the end of Wrap-up.

Why: the request must not be lost while the Agent finishes Call-related activity.

Requirement: remember the request across Call-related states, honor it at the end of
Wrap-up even if Calls are waiting (AGT-3), and drop it at shift end (AGT-7). A request
that arrives as Wrap-up ends is honored at once, because Agent Completed Wrap-Up
(Class 3) precedes the break falling due (Class 4), and routing waits (ORD-3). An
alternative to the flag is for the Staffing Policy to hold the pending break and answer
when Wrap-up ends.

## IMPL-002. Pending shift end is held as a flag

Supports AGT-7, STF-6 to STF-9.

- The Agent has a Boolean attribute *logoutPending*, “false” until the Agent’s shift
  ends.
- Shift Ended sets it to “true” in every *activityState* and changes no state.
- While it is “true”, the Staffing Policy releases the Agent as soon as IMPL-003 and
  IMPL-004 allow.
- Agent Logged Out requires *logoutPending* “true” and *activityState* *Inactive*.

Why: at the scheduled end of a shift the Agent may still be on a Call, or Calls may
still be waiting at closing, so the model must remember that the shift is over.

Requirement: remember that the shift is over until the Agent is released. The time from
Shift Ended to Agent Logged Out is overtime (STF-10), so it is derivable from the Event
History and needs no separate attribute.

## IMPL-003. Release is a sequence of Events

Supports AGT-5, AGT-6, AGT-7, STF-7, STF-8.

- Releasing an Agent means Agent Left Queue for each of the Agent’s Queues, then Agent
  Logged Out once the Agent is *Inactive*.
- An Agent who is *Ready* or *Not Ready* when released goes to *Inactive* and logs out
  at the same instant.
- An Agent who is *Alerting*, *Busy*, or in *Wrap-up* has Agent Left Queue take effect
  at once, as a roster change only (IMPL-006). The Agent goes to *Inactive* at the end
  of Wrap-up, because no Queues remain, and then logs out.
- A break in progress is cut short when the Agent is released: at Shift Ended when the
  shift ends before closing (STF-7), or when the Queue becomes empty when the shift ends
  at closing (STF-8). Until then, a shift that ends at closing lets the break run on.

## IMPL-004. Release at closing is a rule checked at set moments

Supports STF-8, STF-9, ORD-2.

- When *scheduledShiftEnd* equals *scheduledClosing*, the Agent stays joined and is
  released at the first moment, at or after Shift Ended, when the Queue’s *calls* is
  empty and the Agent is not *Alerting*, *Busy*, or in Wrap-up.
- The rule is checked when: Shift Ended occurs; the Agent’s Wrap-up ends; the Agent’s
  break ends; and the Queue becomes empty (by CC Routed Call or by a Caller
  abandoning).
- If Calls are waiting at the end of Wrap-up or of a break, the Agent goes to *Ready*,
  is routed the next Call, and the check repeats at the end of that Call’s Wrap-up.
- The release Events are Class 4 (ORD-2). Routing is Class 5 and abandonment is Class 6,
  so the check that follows the Queue becoming empty runs when that Event has been
  processed, and the release Events join the pending Events at the same instant.
- The release rule is the Staffing Policy’s decision to emit Agent Left Queue. It is not
  a condition on the Agent’s own transitions.

## IMPL-005. Two status attributes: *sessionState* and *activityState*

Supports AGT-6.

Absorbed: the domain model now defines *sessionState* and *activityState* as Agent
attributes (5.1.3.2) with their values and the logout rule (AGT-6). Nothing is left to
decide here. The entry is kept for the record.

- *sessionState* is *Logged In* or *Logged Out*.
- *activityState* applies only while *Logged In*. Entering *Logged In* starts it at
  *Inactive*.
- Logging out is possible only from *Inactive*.

## IMPL-006. Queue membership changes are independent of *activityState*

Supports AGT-4, AGT-5.

- Agent Left Queue is a roster change that can occur in any *activityState* except
  *Inactive* (domain model §4, Note 2).
- While the Agent is *Alerting*, *Busy*, or in *Wrap-up*, it removes the Agent from the
  Queue’s *agents* and the Queue from the Agent’s *queues*, and changes no state. The
  Call keeps its *agent* attribute.
- When Wrap-up ends, the Agent’s *queues* decides the next state: empty goes to
  *Inactive* (IMPL-001). The “Not Ready requested” and “no Queues” branches of the
  transition diagram (5.1.3.3) rest on this check.
- When the Agent is *Ready* or *Not Ready*, leaving the last Queue goes to *Inactive*.
- Each membership change updates both sides of the relationship. How the two sides are
  kept consistent is a design matter.

## IMPL-007. Break timing: due time, start, and end

Supports STF-1 to STF-3.

- A break becomes *due* at *scheduledStart* minus *earlyStartAllowance*.
- At that moment, if the Agent is *Ready*, the Staffing Policy produces Agent Became Not
  Ready and the break starts. Otherwise it produces Agent Requested Not Ready
  (IMPL-001), and the break starts when Wrap-up ends.
- The end of the break is scheduled from the actual start: Agent Became Ready occurs
  when the *duration* has elapsed after the start.

## IMPL-008. Back-to-back breaks do not pass through *Ready*

Supports STF-4.

- Only one break is pending or in progress at a time.
- A break that becomes due while another is pending or in progress waits.
- When the break in progress ends, the waiting break starts at once, with no Agent
  Became Ready between the two.

Why: otherwise the Agent would be *Ready* for an instant, and the Contact Center would
route a waiting Call to the Agent between breaks.

## IMPL-009. A break that has not started is cancelled at shift end

Supports STF-5.

- Shift Ended sets *notReadyPending* to “false”, which cancels a pending break.
- A waiting break that has not started is likewise not taken.

## IMPL-010. Random numbers: seeds and independent streams

Supports SIM-1, SIM-2, SIM-3.

- A base seed is set on the Ensemble. Each Replication’s seed is derived from the base
  seed and the Replication’s index, so a Replication can be rerun on its own.
- Call arrival times are drawn from a random stream used only for arrivals, seeded from
  the Replication’s seed. No Agent, Queue, or distribution setting can change how that
  stream is consumed, so Scenarios with the same time frame and demand get the same
  arrival times (SIM-2).
- Each Call’s random Attributes (*patience*, *complexity*, *prescribedAlertTime*, *requiredWrapUpTime*) are
  drawn when the Call arrives, for every Call whether or not it uses them, and are
  keyed to the Call’s position in the arrival order, not to the order in which Events
  happen (SIM-3). Each draw is a uniform random number per Attribute per Call, turned
  into a value by the inverse CDF of the Queue’s distribution. When a Scenario changes
  a distribution, a Call therefore keeps its place in that distribution (a Call that
  was at the 90th percentile of *complexity* stays there) and only its value moves. An
  unlimited *patience* uses no value, but its draw is still made so the others stay
  aligned.
- *requiredTalkTime* is not drawn. It is the Call’s *complexity* divided by the *skill* of the
  Agent who is routed the Call, computed when the Call is routed.

## IMPL-011. Event processing order

Supports ORD-1 to ORD-5.

- Order pending Events by a key of (Simulation Time, class, tiebreak). The class is the
  number in the ORD-2 table. Within Class 4, the sub-order listed in that table is part
  of the class. The tiebreak is Agent *identity* for Agent Events and the Call’s arrival
  position otherwise (ORD-4).
- Assign the *sequence number* when an Event is processed, not when it is scheduled, so
  it increases with processing order (ORD-1).
- Make routing (Class 5) a step of its own and not part of the Events that make an Agent
  available. Request one routing step per Queue when a Call is queued or an Agent enters
  *Ready* while joined, and ignore duplicates at the same instant. The step pairs
  waiting Calls with available Agents until one side is empty (ORD-3).
- CC Received Call is the exception: it routes, queues, or blocks at once, with the
  Agents available at that moment (ORD-3).
- A new Event at the current instant goes into the same pending set and is ordered by
  its class, so a lower-numbered class runs next (ORD-2).

Why: ordering at one instant changes what happens, and SIM-1 needs it to be the same on
every run.

## IMPL-012. Void Events are cancelled when they would fire

Supports ORD-6.

- A scheduled Event that depends on a condition (a Call’s abandonment, the end of a
  break, a break that has not started, a pending Not Ready request) is checked when it
  comes due. If the condition no longer holds, the Event is dropped without being
  recorded.
- One way to check: each such Event carries a token, such as the Call’s state or a
  per-break identifier, and compares it with the current one when it comes due. This is
  an alternative to removing the Event from the pending set at the moment it becomes
  void. Either way, the dropped Event leaves no trace in the Event History and does not
  use a *sequence number*.
