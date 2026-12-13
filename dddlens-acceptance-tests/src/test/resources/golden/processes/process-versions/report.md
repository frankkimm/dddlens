# Assignment report

## Summary

| DDD role / Hexagonal role | Count |
|---|---:|
| VALUE_OBJECT | 1 |
| ERROR | 0 |
| WARNING | 1 |
| INFO | 2 |
| Source files | 3 |
| Lines of code (without blank lines) | 39 |
| Largest classes (lines) | `com.example.returns.adapter.in.process.ReturnWorkers` (22), `com.example.returns.domain.ReturnRequest` (9), `com.example.returns.ReturnsApplication` (8) |

## Types and roles

| Type | DDD role | Hexagonal role | Source | Overruled |
|---|---|---|---|---|
| `com.example.returns.domain.ReturnRequest` | VALUE_OBJECT |  | YAML_CLASS classes[domain.ReturnRequest] |  |

## Processes

BPMN processes of the application: their versions, where they are deployed, and for each element the work type it hands to code and the code that performs it.

### Returns (`returns`)

- Leading version: `processes/returns.bpmn`, deployed
- Version: `models: returns-recycling.bpmn`, not deployed
- Deployed by: `returns`
- Only in some versions: `Task_recycle (returns.recycle) – models: returns-recycling.bpmn`

| Element | Kind | Work type | Performer | Details |
|---|---|---|---|---|
| Return requested (`Start_requested`) | start-event | – | – | – |
| Inspect goods (`Task_inspect`) | service-task | `returns.inspect` | `com.example.returns.adapter.in.process.ReturnWorkers#inspect` – text | – |
| Refund amount (`Task_refund`) | service-task | `returns.refund` | `com.example.returns.adapter.in.process.ReturnWorkers#refund` – text | – |
| Refunded (`End_refunded`) | end-event | – | – | – |

## Findings

| Severity | Category | Message |
|---|---|---|
| WARNING | PERFORMER_WITHOUT_STEP | DDDLENS-141 ReturnWorkers.recycle performs the work type returns.recycle, which no deployed process model names; the version models: returns-recycling.bpmn names it. |
| INFO | PROCESS_MODEL_INCOMPLETE | DDDLENS-149 Process model processes/returns.bpmn leaves something open: no layout, the picture is laid out by dddlens. |
| INFO | PROCESS_MODEL_INCOMPLETE | DDDLENS-149 Process model returns-recycling.bpmn leaves something open: no layout, the picture is laid out by dddlens. |


## Basis

- Classes from: compiled classes of the project directory (every analysed module has compiled classes)

## Conventions

### Entries that can be left out

| Section | Entry | Covered by |
|---|---|---|
| `classes` | `domain.ReturnRequest` | `profileRules:hexagonal-application` |
