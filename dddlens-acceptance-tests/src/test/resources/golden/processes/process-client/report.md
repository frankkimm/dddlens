# Assignment report

## Summary

| DDD role / Hexagonal role | Count |
|---|---:|
| VALUE_OBJECT | 2 |
| APPLICATION_SERVICE | 4 |
| OUTBOUND_SERVICE | 1 |
| ERROR | 0 |
| WARNING | 2 |
| INFO | 5 |

## Types and roles

| Type | DDD role | Hexagonal role | Source | Overruled |
|---|---|---|---|---|
| `com.example.invoicing.application.port.in.StartInvoicingUseCase` | APPLICATION_SERVICE |  | YAML_RULE use-cases (priority 0) |  |
| `com.example.invoicing.application.port.out.LedgerPort` | OUTBOUND_SERVICE |  | YAML_RULE ports (priority 0) |  |
| `com.example.invoicing.application.steps.BookInvoiceStep` | APPLICATION_SERVICE |  | YAML_RULE steps (priority 0) |  |
| `com.example.invoicing.application.steps.CheckInvoiceStep` | APPLICATION_SERVICE |  | YAML_RULE steps (priority 0) |  |
| `com.example.invoicing.application.steps.InvoiceStep` | APPLICATION_SERVICE |  | YAML_RULE steps (priority 0) |  |
| `com.example.invoicing.domain.Invoice` | VALUE_OBJECT |  | YAML_CLASS classes[domain.Invoice] |  |
| `com.example.invoicing.domain.InvoiceFailure` | VALUE_OBJECT |  | CONVENTION profileRules:hexagonal-application |  |

## Use cases

Everything each use case touches; one diagram per use case in use-cases/. Use cases touching several parts are marked bold.

| Use case | Kind | Input | Callers | Parts | Aggregates | Endpoints | Open ends |
|---|---|---|---|---|---|---|---|
| StartInvoicingUseCase | WRITE |  |  |  |  |  | StartInvoicingUseCase (no inbound adapter) |
| InvoiceStep | WRITE |  | InvoiceWorkers |  |  | external system `LedgerClient` |  |

### Use cases per external system

| Endpoint | Use cases |
|---|---|
| `LedgerClient` | InvoiceStep |

## Processes

BPMN processes of the application: their versions, where they are deployed, and for each element the work type it hands to code and the code that performs it.

### Invoicing (`invoicing`)

- Leading version: `processes/invoice.bpmn`, deployed
- Deployed by: `application`

| Element | Kind | Work type | Performer | Details |
|---|---|---|---|---|
| Invoice received (`Start_received`) | start-event | – | – | – |
| Check invoice (`Task_check`) | service-task | `invoice.check` | `com.example.invoicing.application.steps.CheckInvoiceStep#type` – method<br>`com.example.invoicing.adapter.in.process.InvoiceWorkers#checkAgain` – text | – |
| Rejected (`Boundary_rejected`) | boundary-event (error) | – | – | ⚡ `INVOICE_REJECTED`<br>@ `Task_check` |
| Approve invoice (`Task_approve`) | user-task | assigning: `invoice.assign` | `com.example.invoicing.adapter.in.process.InvoiceWorkers#open` – text | – |
| Book invoice (`Task_book`) | service-task | `invoice.book` | `com.example.invoicing.application.steps.BookInvoiceStep#type` – method | – |
| Archive invoice (`Task_archive`) | service-task | `invoice.archive` | `com.example.invoicing.adapter.in.process.ArchiveWorkers#open` – text | – |
| Unpaid (`Boundary_unpaid`) | boundary-event (error) | – | – | ⚡ `INVOICE_UNPAID`<br>@ `Task_book` |
| Amount above limit? (`Gateway_amount`) | gateway-exclusive | – | – | – |
| Booked (`End_booked`) | end-event | – | – | – |
| Rejected (`End_rejected`) | end-event | – | – | – |
| Unpaid (`End_unpaid`) | end-event | – | – | – |

| Error | Element | Thrown by |
|---|---|---|
| `INVOICE_REJECTED` | `Boundary_rejected` | `com.example.invoicing.adapter.in.process.InvoiceWorkers#open` |
| `INVOICE_UNPAID` | `Boundary_unpaid` | – |

| Variable | Read by | Written by |
|---|---|---|
| `invoiceId` | `Task_check` | `com.example.invoicing.adapter.in.process.InvoiceStarter#start` |

## Findings

| Severity | Category | Message |
|---|---|---|
| WARNING | PROCESS_ERROR_UNKNOWN | DDDLENS-146 InvoiceWorkers throws error code INVOICE_DUPLICATE, which no process model declares. |
| WARNING | PROCESS_ELEMENT_ID_UNKNOWN | DDDLENS-147 InvoiceWorkers.review names element Task_review, which no deployed process model has. |
| INFO | USE_CASE_CHAIN_OPEN | DDDLENS-117 Use case StartInvoicingUseCase: the chain ends at StartInvoicingUseCase (no inbound adapter). |
| INFO | PROCESS_WORK_TYPE_OPEN | DDDLENS-142 ArchiveWorkers.open: the work type of com/example/invoicing/adapter/in/process/ArchiveWorkers.java:26 is known only at run time (registered through com.example.toolkit.Workers.open); it is not bound. |
| INFO | PROCESS_ERROR_UNUSED | DDDLENS-145 Process Invoicing declares error INVOICE_UNPAID, but no code throws it. |
| INFO | PROCESS_VARIABLE_UNSET | DDDLENS-148 Process Invoicing reads variable limit, which neither the code nor the model sets. |
| INFO | PROCESS_MODEL_INCOMPLETE | DDDLENS-149 Process model processes/invoice.bpmn leaves something open: no layout, the picture is laid out by dddlens. |


## Conventions

| Convention | Decided | Examples |
|---|---|---|
| `profileRules` | 1 | `InvoiceFailure` |

### Entries that can be left out

| Section | Entry | Covered by |
|---|---|---|
| `classes` | `domain.Invoice` | `profileRules:hexagonal-application` |
