# Assignment report

## Summary

| DDD role / Hexagonal role | Count |
|---|---:|
| AGGREGATE_ROOT | 2 |
| ENTITY | 1 |
| VALUE_OBJECT | 1 |
| IDENTITY | 3 |
| REPOSITORY | 2 |
| APPLICATION_SERVICE | 2 |
| DOMAIN_COMMAND | 2 |
| SECONDARY_PORT | 1 |
| ERROR | 0 |
| WARNING | 0 |
| INFO | 4 |

## Types and roles

| Type | DDD role | Hexagonal role | Source | Overruled | Bounded context |
|---|---|---|---|---|---|
| `com.example.shop.application.CreateInvoiceCommand` | DOMAIN_COMMAND |  | YAML_RULE commands (priority 0) |  | Billing (aggregate com.example.shop.domain.Invoice) |
| `com.example.shop.application.InvoiceService` | APPLICATION_SERVICE |  | YAML_RULE services (priority 0) |  | Billing (aggregate com.example.shop.domain.Invoice) |
| `com.example.shop.application.OrderService` | APPLICATION_SERVICE |  | YAML_RULE services (priority 0) |  | Ordering (aggregate com.example.shop.domain.Order) |
| `com.example.shop.application.PlaceOrderCommand` | DOMAIN_COMMAND |  | YAML_RULE commands (priority 0) |  | Ordering (aggregate com.example.shop.domain.Order) |
| `com.example.shop.application.port.out.InvoiceRepository` | REPOSITORY |  | YAML_CLASS classes[application.port.out.InvoiceRepository] |  | Billing (aggregate com.example.shop.domain.Invoice) |
| `com.example.shop.application.port.out.OrderRepository` | REPOSITORY |  | YAML_CLASS classes[application.port.out.OrderRepository] |  | Ordering (aggregate com.example.shop.domain.Order) |
| `com.example.shop.application.port.out.PaymentPort` |  | SECONDARY_PORT | YAML_CLASS classes[application.port.out.PaymentPort] |  | Billing (class) |
| `com.example.shop.domain.Invoice` | AGGREGATE_ROOT |  | YAML_CLASS classes[domain.Invoice] |  | Billing (aggregate com.example.shop.domain.Invoice) |
| `com.example.shop.domain.InvoiceId` | IDENTITY |  | YAML_RULE identities (priority 10) | VALUE_OBJECT (YAML_RULE values (priority 0)) | Billing (aggregate com.example.shop.domain.Invoice) |
| `com.example.shop.domain.Order` | AGGREGATE_ROOT |  | YAML_CLASS classes[domain.Order] |  | Ordering (aggregate com.example.shop.domain.Order) |
| `com.example.shop.domain.OrderId` | IDENTITY |  | YAML_RULE identities (priority 10) | VALUE_OBJECT (YAML_RULE values (priority 0)) | Ordering (aggregate com.example.shop.domain.Order) |
| `com.example.shop.domain.OrderLine` | ENTITY |  | YAML_CLASS classes[domain.OrderLine] |  | Ordering (aggregate com.example.shop.domain.Order) |
| `com.example.shop.domain.OrderLineId` | IDENTITY |  | YAML_RULE identities (priority 10) | VALUE_OBJECT (YAML_RULE values (priority 0)) | Ordering (aggregate com.example.shop.domain.Order) |
| `com.example.shop.domain.common.Money` | VALUE_OBJECT |  | YAML_RULE values (priority 0) |  | Shared (package com.example.shop.domain.common..) |

## Bounded contexts

### Ordering

Orders and their lines

- Aggregates: `Order`
- Use cases: `OrderService`
- 7 type(s)
- uses Shared (Shared Kernel): `PlaceOrderCommand` → `Money`, `Order` → `Money`, `OrderLine` → `Money`

### Billing

Invoices and their payment

- Aggregates: `Invoice`
- Use cases: `InvoiceService`
- 6 type(s)
- uses Ordering (Customer/Supplier, declared): `CreateInvoiceCommand` → `OrderId`, `Invoice` → `OrderId`
- uses Shared (Shared Kernel): `CreateInvoiceCommand` → `Money`, `PaymentPort` → `Money`, `Invoice` → `Money`

### Shared (shared kernel)

- Aggregates: –
- Use cases: –
- 1 type(s)

## Use cases

Everything each use case touches; one diagram per use case in use-cases/. Use cases touching several parts are marked bold.

| Use case | Kind | Input | Callers | Parts | Aggregates | Endpoints | Open ends |
|---|---|---|---|---|---|---|---|
| InvoiceService | WRITE | CreateInvoiceCommand |  | Billing | Invoice (W) | external system `PaymentRestClient` | InvoiceService (no inbound adapter), InvoiceRepository (port without adapter) |
| OrderService | WRITE | PlaceOrderCommand |  | Ordering | Order (W) |  | OrderService (no inbound adapter), OrderRepository (port without adapter) |

### Use cases per external system

| Endpoint | Use cases |
|---|---|
| `PaymentRestClient` | InvoiceService |

## Findings

| Severity | Category | Message |
|---|---|---|
| INFO | USE_CASE_CHAIN_OPEN | DDDLENS-117 Use case InvoiceService: the chain ends at InvoiceRepository (port without adapter). |
| INFO | USE_CASE_CHAIN_OPEN | DDDLENS-117 Use case InvoiceService: the chain ends at InvoiceService (no inbound adapter). |
| INFO | USE_CASE_CHAIN_OPEN | DDDLENS-117 Use case OrderService: the chain ends at OrderRepository (port without adapter). |
| INFO | USE_CASE_CHAIN_OPEN | DDDLENS-117 Use case OrderService: the chain ends at OrderService (no inbound adapter). |


## Conventions

- Convention `diagramDefaults` is switched off.

### Entries that can be left out

| Section | Entry | Covered by |
|---|---|---|
| `classes` | `application.port.out.PaymentPort` | `profileRules:hexagonal` |
| `classes` | `domain.Order` | `profileRules:hexagonal` |
| `classes` | `domain.OrderLine` | `profileRules:hexagonal` |
| `rules` | `commands` | `profileRules:hexagonal` |
| `rules` | `identities` | `profileRules:hexagonal` |
| `rules` | `services` | `profileRules:hexagonal` |
| `rules` | `values` | `profileRules:hexagonal` |
