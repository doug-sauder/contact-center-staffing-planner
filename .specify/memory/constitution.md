<!--
Sync Impact Report
Version change: 2.0.1 → 3.0.0
Modified principles:
  - II. Test-First Development (redefined: establishes behavioral
    testing and functional coverage as primary objectives; replaces
    the mandatory line-coverage merge gate with functional coverage
    requirements; clarifies the scope of Red-Green-Refactor;
    refines stochastic testing requirements; adds guidance on
    regression testing and third-party dependencies)
Rationale:
  - Reduce coupling between tests and implementation details.
  - Preserve freedom to refactor without unnecessary test changes.
  - Emphasize verification of specified behavior and independently
    established statistical properties.
  - Avoid redundant testing of third-party dependencies.
Added sections: none
Removed sections: none
Follow-up TODOs:
  - Review existing implementation plans, task lists, and CI
    configuration for consistency with revised Principle II.
-->

# Contact Center Staffing Planner Constitution

## Core Principles

### I. Code Quality & Maintainability
All code MUST be reviewed before merge and MUST pass linting and static analysis with no
suppressed errors. Functions and modules MUST have a single, clearly named
responsibility; duplication MUST be factored out only when a third occurrence appears
(rule of three), not speculatively. Every non-obvious design decision MUST be captured
in a commit message or code comment explaining the "why," not the "what." Dead code and
unused abstractions MUST be removed rather than commented out. Code MUST favor
readability over cleverness: arcane language features and nested anonymous functions
MUST be avoided where a plainer construct would do. Files SHOULD use section-heading
comments marking distinct logical regions so an unfamiliar reader can navigate quickly.

**Rationale**: Staffing calculations and schedules are revisited by different contributors
over time; unreviewed or unexplained code compounds into scheduling errors that are
costly to diagnose once staffing plans are already in production use. Readable,
well-sectioned code shortens that diagnosis time.

### II. Test-First Development

**Behavioral testing.** Tests MUST verify specified behavior through stable interfaces. Tests SHOULD be independent of implementation details and remain valid when the implementation is refactored without changing specified behavior. Test cases SHOULD be derived from functional requirements, acceptance scenarios, domain invariants, boundary conditions, and failure conditions.

**Deterministic logic.** New or changed deterministic behavior MUST follow Red-Green-Refactor. A corresponding test MUST be written and observed to fail for the expected reason before implementation. This includes input validation, boundary conditions, parameter transformations, and deterministic domain rules.

**Stochastic behavior.** Tests MUST verify relevant statistical properties and domain invariants of simulation outcomes. Expected properties SHOULD be established independently of the implementation. Statistical tests MUST use justified tolerances. Tests MUST NOT depend on particular sequences of pseudo-random values unless explicitly required by the specification.

**Third-party dependencies.** Tests SHOULD verify the application's correct use of third-party dependencies. Tests SHOULD NOT duplicate verification of behavior guaranteed by those dependencies.

**Regression testing.** Defect corrections MUST include a regression test that demonstrates the defect before correction, where reproducible. Behavior-preserving refactoring SHOULD require no changes to existing behavioral tests.

**Coverage.** New or modified functional requirements MUST be covered by automated tests. Pull requests MUST preserve existing coverage of unchanged functional requirements. Code coverage metrics MAY be used to identify potential testing gaps but MUST NOT independently determine merge eligibility.

**Rationale:** Staffing outputs directly affect whether a contact center is adequately covered. Silent regressions in calculation logic can result in costly understaffing or overstaffing. Tests provide an executable specification of expected behavior and should support the independent evolution of the implementation. Simulation correctness requires verification of both deterministic behavior and statistical properties.

### III. User Experience Consistency
User-facing interfaces (CLI, API responses, or UI) MUST use consistent terminology,
formatting, and error messages across the planner. Every user-facing error MUST state what
went wrong and what the user can do next; errors MUST NOT surface raw stack traces or internal
identifiers to end users. Breaking changes to input formats or output schemas MUST be
versioned and MUST NOT silently change behavior for existing callers.
**Rationale**: Planners and schedulers rely on predictable inputs and outputs to trust the
tool's recommendations; inconsistent behavior erodes that trust and increases support burden.

### IV. Performance & Scalability
Performance MUST be treated as an explicit design consideration from the outset —
algorithmic choices MUST NOT foreclose reasonable performance later — but performance
MUST be subordinate to correctness and simplicity in the early stages of development.
Premature optimization MUST NOT be undertaken before core calculation and scheduling
logic is correct and well-tested. Because actual performance depends on deployment
characteristics (dataset size, site count, infrastructure) as much as on code, specific
performance targets (e.g., response-time thresholds) MUST be deferred until
representative deployment scenarios are known, and MUST then be captured and revisited
as a distinct specification rather than assumed at design time.

**Rationale**: Optimizing before correctness is established risks locking in flawed
logic under a veneer of speed, and performance targets set without knowledge of real
deployment conditions are guesses that create false precision.

### V. Observability & Simplicity
Every component MUST emit structured, actionable logs for calculation inputs, decisions, and
outputs so that a specific staffing recommendation can be traced back to the data that
produced it. New abstractions, dependencies, or configuration options MUST be justified by a
concrete, current requirement — not a hypothetical future one (YAGNI). Prefer the simplest
design that satisfies the current spec; added complexity MUST be called out and justified in
the plan's Complexity Tracking section.

**Rationale**: Staffing recommendations must be explainable to operations stakeholders, and
unexplained complexity makes both debugging and onboarding new contributors disproportionately
slow relative to the value it adds.

## Quality Gates

All pull requests MUST pass:

 - automated tests (unit and integration)
 - linting/static analysis
 - code review by at least one other contributor before merge.

Any exception to a gate
(e.g., merging with a known failing non-blocking test) MUST be explicitly approved by the
reviewer and recorded in the PR description with a rationale and follow-up plan.

## Development Workflow

Features MUST originate from a spec (via `/speckit-specify`) before implementation begins.
Implementation plans MUST include a Constitution Check confirming alignment with the
principles above before task breakdown starts. Any deviation from a principle MUST be
recorded in the plan's Complexity Tracking table with the simpler alternative that was
rejected and why.

## Governance

This constitution supersedes all other project practices, style guides, and undocumented
conventions. Amendments require: (1) a documented rationale for the change, (2) an update to
this file following the Sync Impact Report format, and (3) a version bump following semantic
versioning — MAJOR for incompatible governance or principle removals/redefinitions, MINOR for
new principles or materially expanded guidance, PATCH for clarifications and wording fixes.
All PRs and reviews MUST verify compliance with this constitution; unjustified complexity
MUST be flagged in review and either justified or removed before merge.

**Version**: 3.0.0 | **Ratified**: 2026-09-23 | **Last Amended**: 2026-12-15
