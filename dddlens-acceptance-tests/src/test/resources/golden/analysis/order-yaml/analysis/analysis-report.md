# Analysis of order-yaml

## Summary

| | |
|---|---|
| Application | order-yaml 1.0.0 |
| dddlens | ${dddlens.version} |
| Status | complete |
| Profile | hexagonal (determined) |
| Base package | `com.example.order` |
| Types in scope | 14 |
| with a role from the proposal | 14 |
| with a role from the code | 0 |
| without a role (open) | 0 |
| Files written | `../dddlens.yaml`, `analysis-report.md`, `analysis.json` |

## Profiles

| Profile | Score | Coverage | Characteristics |
|---|---|---|---|
| hexagonal | 1.00 | 1.00 | framework-free domain (mandatory, fulfilled): 9 types in domain.. without framework references<br>aggregate (mandatory, fulfilled): 1 domain types with an identity held by no other<br>ports (mandatory, fulfilled): 2 port interfaces outside the adapters |
| hexagonal-application | 0.00 | 0.86 | ports in both directions (mandatory, not fulfilled): 0 inbound and 2 outbound ports<br>adapters (mandatory, not fulfilled): 0 types in the adapter packages<br>no aggregate (mandatory, not fulfilled): 1 domain types with an identity held by no other |
| layered | 0.00 | 0.00 | persistence entities (mandatory, not fulfilled): 0 types with a persistence annotation<br>no own domain layer (mandatory, not fulfilled): a framework-free domain package exists<br>repositories (mandatory, not fulfilled): 0 repositories |

Reason: Best score, at least 0.60 and 0.05 ahead of the next profile.

## Rules

| Id | Pattern | Role | Priority | Matches | Confidence | Evidence |
|---|---|---|---|---|---|---|
| `identities` | `domain.. record *Id` | IDENTITY | 10 | 2: OrderId, OrderLineId | high | NAME_SUFFIX Id; TYPE_KIND record; PACKAGE domain.. |
| `values` | `domain.. record` | VALUE_OBJECT | 0 | 5: Address, Money, OrderId, OrderLineId, OrderPlaced | medium | TYPE_KIND record; PACKAGE domain.. |

## Single assignments

| Class | Role | Details | Confidence | Evidence |
|---|---|---|---|---|
| `com.example.order.application.FindOrdersQuery` | DOMAIN_COMMAND | `query` | high | SIGNATURE parameter of a use case; NAME_SUFFIX Query; PACKAGE application.. |
| `com.example.order.application.OrderQueryPort` | SECONDARY_PORT |  | medium | NAME_SUFFIX Port; TYPE_KIND interface; PACKAGE application.. |
| `com.example.order.application.OrderService` | APPLICATION_SERVICE |  | high | DEPENDENCY uses outbound ports; NAME_SUFFIX Service; TYPE_KIND class; PACKAGE application.. |
| `com.example.order.application.OrderSummary` | READ_MODEL |  | high | SIGNATURE returned by a reading port (OrderQueryPort); TYPE_KIND record; PACKAGE application.. |
| `com.example.order.application.PlaceOrderCommand` | DOMAIN_COMMAND |  | high | SIGNATURE parameter of a use case; NAME_SUFFIX Command; PACKAGE application.. |
| `com.example.order.domain.Order` | AGGREGATE_ROOT | `identity: orderId` | high | SIGNATURE loaded and saved (OrderRepository); DEPENDENCY identity field (orderId); PACKAGE domain.. |
| `com.example.order.domain.OrderLine` | ENTITY |  | high | DEPENDENCY held by an aggregate; DEPENDENCY identity field (lineId); PACKAGE domain.. |
| `com.example.order.domain.OrderPlaced` | DOMAIN_EVENT |  | medium | NAME_SUFFIX Placed; TYPE_KIND record; PACKAGE domain.. |
| `com.example.order.domain.OrderRepository` | REPOSITORY | `aggregate: Order` | high | SIGNATURE loads and saves (Order); TYPE_KIND interface; PACKAGE domain.. |
| `com.example.order.domain.PricingPolicy` | DOMAIN_SERVICE |  | high | SIGNATURE no state; TYPE_KIND class; PACKAGE domain.. |

## Scope and adapters

- Scope: `application..`, `domain..`
- Roles inherited by implementations: no
- Adapter section: none
- Ignored packages: none

## Partitioning

No bounded contexts proposed: cut by layers first

## Open

Types without a role: none

Findings of the self-check: none

## Next steps

- Check the rules and single assignments marked uncertain and the open types.
- No writing use case was found; set diagrams.allUseCases: true to draw sequences of reading use cases too.
- Topic diagrams and flows (diagrams.topics, diagrams.aggregateFlows) are not proposed.
- Groups of outbound adapters (adapters.out.groups) are not proposed.
- Title and language of the output (output.title, output.language) are not proposed.
- Read and write relations (readsFrom, writesTo, projectionOf) are proposed only where the code shows them.
