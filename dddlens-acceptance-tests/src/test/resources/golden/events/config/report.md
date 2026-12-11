# Assignment report

## Summary

| DDD role / Hexagonal role | Count |
|---|---:|
| VALUE_OBJECT | 1 |
| APPLICATION_SERVICE | 1 |
| SECONDARY_PORT | 1 |
| ERROR | 0 |
| WARNING | 0 |
| INFO | 1 |

## Types and roles

| Type | DDD role | Hexagonal role | Source | Overruled |
|---|---|---|---|---|
| `com.example.events.config.application.Notifications` |  | SECONDARY_PORT | YAML_CLASS classes[application.Notifications] |  |
| `com.example.events.config.application.ShippingService` | APPLICATION_SERVICE |  | YAML_CLASS classes[application.ShippingService] |  |
| `com.example.events.config.domain.Shipment` | VALUE_OBJECT |  | YAML_CLASS classes[domain.Shipment] |  |

## Use cases

Everything each use case touches; one diagram per use case in use-cases/. Use cases touching several parts are marked bold.

| Use case | Kind | Input | Callers | Parts | Aggregates | Endpoints | Open ends |
|---|---|---|---|---|---|---|---|
| ShippingService | WRITE |  |  |  |  | channel `invoices.topic` (R), channel `shipments.queue` (R) | ShippingService (no inbound adapter) |
| PaymentListener | UNKNOWN |  |  |  |  |  |  |
| ReturnListener | UNKNOWN |  |  |  |  |  |  |

### Use cases per channel

| Endpoint | Use cases |
|---|---|
| `invoices.topic` | ShippingService |
| `shipments.queue` | ShippingService |

## Channels

Message channels the application sends to or receives from, with the key of the configuration that names them and its values per profile.

| Channel | Technology | Direction | Class | Key | Values per profile | Target | Distribution | Basis |
|---|---|---|---|---|---|---|---|---|
| `invoices.topic` | kafka | sends | `com.example.events.config.messaging.NotificationsAdapter#invoice` | `invoices.topic` | default: `invoices`; dev: `dev.invoices` | – | – | configuration |
| `payments.topic` | kafka | receives | `com.example.events.config.messaging.PaymentListener#paid` | `payments.topic` | default: `billing.payments` | – | – | configuration |
| `returns.queue` | jms | receives | `com.example.events.config.messaging.ReturnListener#returned` | `returns.queue` | default: `returns` | – | – | configuration |
| `shipments.queue` | jms | sends | `com.example.events.config.messaging.NotificationsAdapter#shipped` | `shipments.queue` | default: `shipments`; dev: `dev.shipments`; prod: `${SHIPMENTS_QUEUE}` (environment variable) | – | – | configuration |

## Findings

| Severity | Category | Message |
|---|---|---|
| INFO | USE_CASE_CHAIN_OPEN | DDDLENS-117 Use case ShippingService: the chain ends at ShippingService (no inbound adapter). |


## Conventions

| Convention | Decided | Examples |
|---|---|---|
| `technicalPackages` | 1 | `com.example.events.config..` |

- Convention `diagramDefaults` is switched off.
