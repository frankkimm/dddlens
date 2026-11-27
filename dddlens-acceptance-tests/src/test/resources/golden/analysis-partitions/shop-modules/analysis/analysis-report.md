# Analysis of shop-modules

## Summary

| | |
|---|---|
| Application | shop-modules 1.0.0 |
| dddlens | ${dddlens.version} |
| Status | complete |
| Profile | hexagonal (determined) |
| Base package | `com.example.shop` |
| Types in scope | 16 |
| with a role from the proposal | 13 |
| with a role from the code | 0 |
| without a role (open) | 3 |
| Files written | `../dddlens.yaml`, `analysis-report.md`, `analysis.json` |

## Profiles

| Profile | Score | Coverage | Characteristics |
|---|---|---|---|
| hexagonal | 0.81 | 0.81 | framework-free domain (mandatory, fulfilled): 7 types in billing.domain.., catalog.domain.., shared.domain.., shipping.domain.. without framework references<br>aggregate (mandatory, fulfilled): 3 domain types with an identity held by no other<br>ports (mandatory, fulfilled): 3 port interfaces outside the adapters |
| hexagonal-application | 0.00 | 0.73 | ports in both directions (mandatory, not fulfilled): 0 inbound and 3 outbound ports<br>adapters (mandatory, fulfilled): 6 types in the adapter packages<br>no aggregate (mandatory, not fulfilled): 3 domain types with an identity held by no other |
| layered | 0.00 | 0.00 | persistence entities (mandatory, not fulfilled): 0 types with a persistence annotation<br>no own domain layer (mandatory, not fulfilled): a framework-free domain package exists<br>repositories (mandatory, not fulfilled): 0 repositories |

Reason: Best score, at least 0.60 and 0.05 ahead of the next profile.

## Rules

none

## Single assignments

| Class | Role | Details | Confidence | Evidence |
|---|---|---|---|---|
| `com.example.shop.billing.application.CreateInvoiceService` | APPLICATION_SERVICE |  | medium | DEPENDENCY uses outbound ports; NAME_SUFFIX Service; TYPE_KIND class; PACKAGE billing.application..; MODULE_LIBRARY org.springframework:spring-web (suggests INBOUND_ADAPTER) |
| `com.example.shop.billing.application.Invoices` | SECONDARY_PORT |  | medium | SUPERTYPE implemented by an adapter; TYPE_KIND interface; PACKAGE billing.application..; MODULE_LIBRARY org.springframework:spring-web (suggests INBOUND_ADAPTER) |
| `com.example.shop.billing.domain.Invoice` | AGGREGATE_ROOT | `identity: id` | medium | DEPENDENCY identity field (id); PACKAGE billing.domain..; MODULE_LIBRARY org.springframework:spring-web (suggests INBOUND_ADAPTER) |
| `com.example.shop.billing.domain.InvoiceId` | IDENTITY |  | medium | SIGNATURE identity field (Invoice); NAME_SUFFIX Id; TYPE_KIND record; PACKAGE billing.domain..; MODULE_LIBRARY org.springframework:spring-web (suggests INBOUND_ADAPTER) |
| `com.example.shop.catalog.application.FindProductService` | APPLICATION_SERVICE |  | medium | DEPENDENCY uses outbound ports; NAME_SUFFIX Service; TYPE_KIND class; PACKAGE catalog.application..; MODULE_LIBRARY org.springframework:spring-web (suggests INBOUND_ADAPTER) |
| `com.example.shop.catalog.application.Products` | SECONDARY_PORT |  | medium | SUPERTYPE implemented by an adapter; TYPE_KIND interface; PACKAGE catalog.application..; MODULE_LIBRARY org.springframework:spring-web (suggests INBOUND_ADAPTER) |
| `com.example.shop.catalog.domain.Product` | AGGREGATE_ROOT | `identity: id` | medium | DEPENDENCY identity field (id); PACKAGE catalog.domain..; MODULE_LIBRARY org.springframework:spring-web (suggests INBOUND_ADAPTER) |
| `com.example.shop.catalog.domain.ProductId` | IDENTITY |  | medium | SIGNATURE identity field (Product); NAME_SUFFIX Id; TYPE_KIND record; PACKAGE catalog.domain..; MODULE_LIBRARY org.springframework:spring-web (suggests INBOUND_ADAPTER) |
| `com.example.shop.shared.domain.Money` | VALUE_OBJECT |  | high | TYPE_KIND record; PACKAGE shared.domain..; MODULE_LIBRARY no framework, used by all modules |
| `com.example.shop.shipping.application.ShipOrderService` | APPLICATION_SERVICE |  | high | DEPENDENCY uses outbound ports; NAME_SUFFIX Service; TYPE_KIND class; PACKAGE shipping.application..; MODULE_NAME shipping-application |
| `com.example.shop.shipping.application.Shipments` | SECONDARY_PORT |  | high | SUPERTYPE implemented by an adapter; TYPE_KIND interface; PACKAGE shipping.application..; MODULE_NAME shipping-application |
| `com.example.shop.shipping.domain.Shipment` | AGGREGATE_ROOT | `identity: id` | high | DEPENDENCY identity field (id); PACKAGE shipping.domain..; MODULE_NAME shipping-domain |
| `com.example.shop.shipping.domain.ShipmentId` | IDENTITY |  | high | SIGNATURE identity field (Shipment); NAME_SUFFIX Id; TYPE_KIND record; PACKAGE shipping.domain..; MODULE_NAME shipping-domain |

## Scope and adapters

- Scope: `billing.application..`, `billing.domain..`, `catalog.application..`, `catalog.domain..`, `shared.domain..`, `shipping.application..`, `shipping.domain..`
- Roles inherited by implementations: no
- Adapter section: none
- Ignored packages: none

## Partitioning

| Bounded context | Pattern | Reason |
|---|---|---|
| billing | `shop-billing` | module with domain, application, adapters, name without layer |
| catalog | `shop-catalog` | module with domain, application, adapters, name without layer |
| shared (shared kernel) | `shop-shared` | module without a subject of its own, used by at least two subjects |
| shipping | `shipping-adapter`, `shipping-application`, `shipping-domain` | aggregating module shop-shipping with 3 modules with domain, application, adapters, name without layer |

## Open

Types without a role:
- `com.example.shop.billing.application.CreateInvoice`
- `com.example.shop.catalog.application.FindProduct`
- `com.example.shop.shipping.application.ShipOrder`

Findings of the self-check:
- WARNING DDDLENS-103 com.example.shop.billing.application.CreateInvoice has no role.
- WARNING DDDLENS-103 com.example.shop.catalog.application.FindProduct has no role.
- WARNING DDDLENS-103 com.example.shop.shipping.application.ShipOrder has no role.

## Next steps

- Check the rules and single assignments marked uncertain and the open types.
- Topic diagrams and flows (diagrams.topics, diagrams.aggregateFlows) are not proposed.
- Groups of outbound adapters (adapters.out.groups) are not proposed.
- Title and language of the output (output.title, output.language) are not proposed.
- Read and write relations (readsFrom, writesTo, projectionOf) are proposed only where the code shows them.
