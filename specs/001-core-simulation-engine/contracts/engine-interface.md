# Contract: Engine interface (library and CLI)

## Library

```java
import ccsim.Ccsim;
import ccsim.scenario.Scenario;
import ccsim.run.RunReport;

Scenario scenario = Ccsim.loadScenario(Path.of("scenario.json"));   // parses and validates; throws ScenarioException

RunReport report = Ccsim.runEnsemble(
    scenario,
    100,                                  // replications
    12345L,                               // base seed
    Path.of("out/2026-12-10-baseline"));  // output directory
```

| Call | Behavior |
|---|---|
| `Ccsim.loadScenario(Path)` and `Ccsim.loadScenario(String json)` | Reads a Scenario (structure in `scenario.schema.json`), applies every validation rule, and returns an immutable `Scenario` record. On any violation throws `ScenarioException` listing **all** violations. No Replication runs. Unknown fields are a violation. |
| `Ccsim.runEnsemble(scenario, replications, baseSeed, outputDir)` | Runs Replications 0 to N-1 in order. Writes one file per successful Replication. Continues after a failed Replication. Returns a `RunReport` (see data-model.md section 4). Creates `outputDir` if missing; replaces an existing `rep-NNNNN.parquet` of the same name. |
| `Ccsim.runReplication(scenario, seed, outputFile)` | Runs one Replication from its seed and writes its file. Used by `runEnsemble` and to rerun a single Replication. Tests use the overload `runReplication(scenario, seed, callSource, outputFile)`, a public test seam that supplies the planned Calls (research R-9); clients do not need it. |

A `runEnsemble` overload without `baseSeed` picks one, and the report states it so the run can be repeated (spec Assumptions). Library methods are safe to call from several threads for different output directories; a single Ensemble runs its Replications sequentially.

## CLI

The build produces one runnable JAR, `ccsim.jar`. Below it is shortened to `ccsim`.

```
java -jar ccsim.jar validate SCENARIO.json
java -jar ccsim.jar run SCENARIO.json --replications N [--seed S] --out DIR [--report NAME] [--force]
java -jar ccsim.jar rerun SCENARIO.json --seed REPLICATION_SEED --out FILE.parquet [--force]
```

`run` refuses an `--out` directory that exists and is not empty, and `rerun` refuses an `--out` file that exists, unless `--force` is given. With `--force`, only the files the command writes are replaced; nothing else in the directory is deleted. The library methods do not have this check (see the table above).

The run report is always written inside `DIR`. `--report` takes a plain file name (default `run-report.json`); a name containing a path separator is a usage error. This keeps every file the command writes inside the directory that the non-empty check covers.

| Exit code | Meaning |
|---|---|
| 0 | Every requested Replication succeeded |
| 1 | The Scenario is invalid; nothing ran |
| 2 | The run finished, but one or more Replications failed (the others' files are intact) |
| 3 | Usage error (missing or unreadable file, bad arguments, output location refused without `--force`) |

## Errors

Every user-facing error states what is wrong and what to do next, and carries the rule it comes from. It never shows a stack trace or internal identifier.

```
Scenario "weekday-baseline" is invalid (2 problems):
  [8.5 Note 3] Queue "q1" can have unlimited patience, but no Agent who joins it has a shift ending at the closing time (20:00). Calls could wait forever. Give at least one Agent a scheduledShiftEnd equal to the closing time, or set a finite patience distribution.
  [8.5 Note 2] Agent "a07": break at 12:00 overlaps the break at 11:45 (duration 30 min). Move or shorten one of them.
```

A failed Replication appears in the run report with its index, seed and reason, and the log carries the same fields. The reported reason for an engine defect says that the Replication can be rerun from its seed with `rerun`.

## What the interface never does

- It never returns or writes metrics, summaries or aggregates (FR-017).
- It never keeps a database or catalog of past runs (that is feature 002).
- It never changes the Scenario's meaning with a default: a missing required field is a validation error (FR-001).
