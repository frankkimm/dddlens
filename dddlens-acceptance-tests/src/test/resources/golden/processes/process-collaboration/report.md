# Assignment report

## Summary

| DDD role / Hexagonal role | Count |
|---|---:|
| VALUE_OBJECT | 1 |
| ERROR | 0 |
| WARNING | 1 |
| INFO | 1 |

## Types and roles

| Type | DDD role | Hexagonal role | Source | Overruled |
|---|---|---|---|---|
| `com.example.ordering.domain.Order` | VALUE_OBJECT |  | YAML_CLASS classes[domain.Order] |  |

## Processes

BPMN processes of the application: their versions, where they are deployed, and for each element the work type it hands to code and the code that performs it.

### Ordering (`ordering`)

- Leading version: `processes/ordering.bpmn`, deployed
- Deployed by: `application`

| Element | Kind | Work type | Performer | Details |
|---|---|---|---|---|
| Order placed (`Start_ordered`) | start-event (message) | – | – | ✉ `order.placed` |
| Confirm order (`Task_confirm`) | service-task | `order.confirm` | `com.example.ordering.adapter.in.process.OrderWorkers#open` – text | – |
| Collect payment (`Call_payment`) | call-activity | – | – | → `payment` |
| Cancelled (`Boundary_cancelled`) | boundary-event (message) | – | – | ✉ `order.cancelled`<br>@ `Call_payment` |
| Three days (`Boundary_late`) | boundary-event (timer) | – | – | ⏱ `P3D`<br>@ `Call_payment` |
| Remind customer (`Task_remind`) | service-task | `order.remind` | `com.example.ordering.adapter.in.process.OrderWorkers#open` – text | – |
| Paid (`End_paid`) | end-event | – | – | – |
| Cancelled (`End_cancelled`) | end-event | – | – | – |
| Reminded (`End_reminded`) | end-event | – | – | – |

| Message | Element | Sent by | Channel |
|---|---|---|---|
| `order.placed` | `Start_ordered` | from outside | – |
| `order.cancelled` | `Boundary_cancelled` | `com.example.ordering.adapter.in.process.OrderWorkers#cancelled` | – |

**Participants**: Order service (`ordering`), Customer

- Order: Customer → Order placed
- Confirmation: Confirm order → Customer
- Cancellation: Customer → Cancelled

## Findings

| Severity | Category | Message |
|---|---|---|
| WARNING | CALLED_PROCESS_MISSING | DDDLENS-143 Step Collect payment of process Ordering calls process payment, which is not among the analysed models. |
| INFO | PROCESS_MODEL_INCOMPLETE | DDDLENS-149 Process model processes/ordering.bpmn leaves something open: no layout, the picture is laid out by dddlens. |


## Conventions

### Entries that can be left out

| Section | Entry | Covered by |
|---|---|---|
| `classes` | `domain.Order` | `profileRules:hexagonal-application` |
