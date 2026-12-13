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
| `com.example.payments.domain.Payment` | VALUE_OBJECT |  | YAML_CLASS classes[domain.Payment] |  |

## Processes

BPMN processes of the application: their versions, where they are deployed, and for each element the work type it hands to code and the code that performs it.

### Payment (`payment`)

- Leading version: `processes/payment.bpmn`, deployed
- Deployed by: `application`

| Element | Kind | Work type | Performer | Details |
|---|---|---|---|---|
| Payment due (`Start_due`) | start-event | – | – | – |
| Wait for the bank (`Gateway_wait`) | gateway-event-based | – | – | – |
| Payment received (`Catch_received`) | intermediate-catch-event (message) | – | – | ✉ `payment.received` |
| Payment refunded (`Catch_refunded`) | intermediate-catch-event (message) | – | – | ✉ `payment.refunded` |
| Fourteen days (`Catch_late`) | intermediate-catch-event (timer) | – | – | ⏱ `P14D` |
| Send receipt (`Task_receipt`) | service-task | `payment.receipt` | `com.example.payments.adapter.in.messaging.PaymentListener#open` – text | – |
| Paid (`End_paid`) | end-event | – | – | – |
| Refunded (`End_refunded`) | end-event | – | – | – |
| Overdue (`End_overdue`) | end-event | – | – | – |

| Message | Element | Sent by | Channel |
|---|---|---|---|
| `payment.received` | `Catch_received` | `com.example.payments.adapter.in.messaging.PaymentListener#onMessage` | `payments.received` – configuration |
| `payment.refunded` | `Catch_refunded` | – | – |

## Findings

| Severity | Category | Message |
|---|---|---|
| WARNING | MESSAGE_WITHOUT_SENDER | DDDLENS-144 Process Payment waits for message payment.refunded, but no code sends it. |
| INFO | PROCESS_MODEL_INCOMPLETE | DDDLENS-149 Process model processes/payment.bpmn leaves something open: no layout, the picture is laid out by dddlens. |


## Conventions

### Entries that can be left out

| Section | Entry | Covered by |
|---|---|---|
| `classes` | `domain.Payment` | `profileRules:hexagonal-application` |
