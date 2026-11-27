# Analysis of order-adapters

## Summary

| | |
|---|---|
| Application | order-adapters 1.0.0 |
| dddlens | ${dddlens.version} |
| Status | complete |
| Profile | hexagonal (determined) |
| Base package | `com.example.shop` |
| Types in scope | 13 |
| with a role from the proposal | 13 |
| with a role from the code | 0 |
| without a role (open) | 0 |
| Files written | `../dddlens.yaml`, `analysis-report.md`, `analysis.json` |

## Profiles

| Profile | Score | Coverage | Characteristics |
|---|---|---|---|
| hexagonal | 1.00 | 1.00 | framework-free domain (mandatory, fulfilled): 3 types in domain.. without framework references<br>aggregate (mandatory, fulfilled): 1 domain types with an identity held by no other<br>ports (mandatory, fulfilled): 5 port interfaces outside the adapters |
| hexagonal-application | 0.00 | 0.96 | ports in both directions (mandatory, fulfilled): 2 inbound and 3 outbound ports<br>adapters (mandatory, fulfilled): 10 types in the adapter packages<br>no aggregate (mandatory, not fulfilled): 1 domain types with an identity held by no other |
| layered | 0.00 | 0.40 | persistence entities (mandatory, fulfilled): 2 types with a persistence annotation<br>no own domain layer (mandatory, not fulfilled): a framework-free domain package exists<br>repositories (mandatory, fulfilled): 1 repositories |

Reason: Best score, at least 0.60 and 0.05 ahead of the next profile.

## Rules

| Id | Pattern | Role | Priority | Matches | Confidence | Evidence |
|---|---|---|---|---|---|---|
| `use-cases` | `application.port.in.. interface` | APPLICATION_SERVICE | 0 | 2: FindOrderUseCase, PlaceOrderUseCase | high | SIGNATURE single method; NAME_SUFFIX UseCase; TYPE_KIND interface; PACKAGE application.port.in.. |
| `outbound-ports` | `application.port.out.. interface *Port` | OUTBOUND_SERVICE | 0 | 2: OrderQueryPort, PaymentPort | high | SUPERTYPE implemented by an adapter; NAME_SUFFIX Port; TYPE_KIND interface; PACKAGE application.port.out.. |

## Single assignments

| Class | Role | Details | Confidence | Evidence |
|---|---|---|---|---|
| `com.example.shop.application.model.OrderSummary` | READ_MODEL |  | high | SIGNATURE returned by a reading port (OrderQueryPort); TYPE_KIND record; PACKAGE application.model.. |
| `com.example.shop.application.port.in.FindOrderQuery` | DOMAIN_COMMAND | `query` | high | SIGNATURE parameter of a use case; NAME_SUFFIX Query; PACKAGE application.port.in.. |
| `com.example.shop.application.port.in.PlaceOrderCommand` | DOMAIN_COMMAND |  | high | SIGNATURE parameter of a use case; NAME_SUFFIX Command; PACKAGE application.port.in.. |
| `com.example.shop.application.port.out.OrderRepository` | REPOSITORY | `aggregate: Order` | high | SIGNATURE takes or returns (Order); NAME_SUFFIX Repository; TYPE_KIND interface; PACKAGE application.port.out.. |
| `com.example.shop.domain.Order` | AGGREGATE_ROOT | `identity: id` | high | SIGNATURE loaded and saved (OrderRepository); DEPENDENCY identity field (id); PACKAGE domain.. |
| `com.example.shop.domain.OrderId` | IDENTITY |  | high | SIGNATURE identity field (Order); NAME_SUFFIX Id; TYPE_KIND record; PACKAGE domain.. |
| `com.example.shop.domain.OrderLine` | VALUE_OBJECT |  | medium | TYPE_KIND record; PACKAGE domain.. |

## Scope and adapters

- Scope: `application..`, `domain..`
- Roles inherited by implementations: yes
- Adapter section: `apiModelPackage: api.rest.model`, `in.package: adapter.in..`, `out.package: adapter.out..`, `out.portPackage: application.port.out..`, `out.schema.liquibaseChangelogs: db/changelog`
- Ignored packages: none

## Partitioning

No bounded contexts proposed: cut by layers first

## Open

Types without a role: none

Findings of the self-check: none

## Next steps

- Check the rules and single assignments marked uncertain and the open types.
- Topic diagrams and flows (diagrams.topics, diagrams.aggregateFlows) are not proposed.
- Groups of outbound adapters (adapters.out.groups) are not proposed.
- Title and language of the output (output.title, output.language) are not proposed.
- Read and write relations (readsFrom, writesTo, projectionOf) are proposed only where the code shows them.
