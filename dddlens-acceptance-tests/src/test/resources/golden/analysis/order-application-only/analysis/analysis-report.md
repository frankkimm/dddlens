# Analysis of order-application-only

## Summary

| | |
|---|---|
| Application | order-application-only 1.0.0 |
| dddlens | ${dddlens.version} |
| Status | complete |
| Profile | hexagonal-application (determined) |
| Base package | `com.example.orderimport` |
| Types in scope | 10 |
| with a role from the proposal | 10 |
| with a role from the code | 0 |
| without a role (open) | 0 |
| Files written | `../dddlens.yaml`, `analysis-report.md`, `analysis.json` |

## Profiles

| Profile | Score | Coverage | Characteristics |
|---|---|---|---|
| hexagonal-application | 1.00 | 1.00 | ports in both directions (mandatory, fulfilled): 1 inbound and 2 outbound ports<br>adapters (mandatory, fulfilled): 3 types in the adapter packages<br>no aggregate (mandatory, fulfilled): 0 domain types with an identity held by no other |
| hexagonal | 0.00 | 1.00 | framework-free domain (mandatory, not fulfilled): no domain package<br>aggregate (mandatory, not fulfilled): 0 domain types with an identity held by no other<br>ports (mandatory, fulfilled): 3 port interfaces outside the adapters |
| layered | 0.00 | 0.00 | persistence entities (mandatory, not fulfilled): 0 types with a persistence annotation<br>no own domain layer (mandatory, fulfilled): the entities serve as domain model<br>repositories (mandatory, not fulfilled): 0 repositories |

Reason: Best score, at least 0.60 and 0.05 ahead of the next profile.

## Rules

| Id | Pattern | Role | Priority | Matches | Confidence | Evidence |
|---|---|---|---|---|---|---|
| `application-models` | `application.model.. record` | APPLICATION_MODEL | 0 | 2: ImportResult, OrderOverview | medium | TYPE_KIND record; PACKAGE application.model.. |
| `outbound-ports` | `application.port.out.. interface` | SECONDARY_PORT | 0 | 2: CatalogPort, OrderSourcePort | high | SUPERTYPE implemented by an adapter; NAME_SUFFIX Port; TYPE_KIND interface; PACKAGE application.port.out.. |
| `secondary-adapters` | `adapter.out.. class` | SECONDARY_ADAPTER | 0 | 2: CatalogClient, OrderSourceClient | high | SUPERTYPE implements an outbound port; PACKAGE adapter.out.. |

## Single assignments

| Class | Role | Details | Confidence | Evidence |
|---|---|---|---|---|
| `com.example.orderimport.adapter.in.OrderImportResource` | PRIMARY_ADAPTER |  | high | DEPENDENCY calls a use case or serves an inbound interface; PACKAGE adapter.in.. |
| `com.example.orderimport.application.port.in.ImportOrdersCommand` | DOMAIN_COMMAND |  | high | SIGNATURE parameter of a use case; NAME_SUFFIX Command; PACKAGE application.port.in.. |
| `com.example.orderimport.application.port.in.ImportOrdersUseCase` | APPLICATION_SERVICE, PRIMARY_PORT |  | high | SIGNATURE single method; NAME_SUFFIX UseCase; TYPE_KIND interface; PACKAGE application.port.in.. |
| `com.example.orderimport.application.usecase.ImportOrdersHandler` | APPLICATION_SERVICE |  | high | SUPERTYPE implements a use case; NAME_SUFFIX Handler; PACKAGE application.usecase.. |

## Scope and adapters

- Scope: `adapter..`, `application..`
- Roles inherited by implementations: no
- Adapter section: `in.package: adapter.in..`, `out.package: adapter.out..`, `out.portPackage: application.port.out..`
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
