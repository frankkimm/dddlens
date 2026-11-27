# Analysis of payment

## Summary

| | |
|---|---|
| Application | payment 1.0.0 |
| dddlens | ${dddlens.version} |
| Status | complete |
| Profile | hexagonal (determined) |
| Base package | `com.example.payment` |
| Types in scope | 6 |
| with a role from the proposal | 6 |
| with a role from the code | 0 |
| without a role (open) | 0 |
| Files written | `../dddlens.yaml`, `analysis-report.md`, `analysis.json` |

## Profiles

| Profile | Score | Coverage | Characteristics |
|---|---|---|---|
| hexagonal | 1.00 | 1.00 | framework-free domain (mandatory, fulfilled): 2 types in domain.. without framework references<br>aggregate (mandatory, fulfilled): 1 domain types with an identity held by no other<br>ports (mandatory, fulfilled): 2 port interfaces outside the adapters |
| hexagonal-application | 0.00 | 1.00 | ports in both directions (mandatory, fulfilled): 1 inbound and 1 outbound ports<br>adapters (mandatory, fulfilled): 3 types in the adapter packages<br>no aggregate (mandatory, not fulfilled): 1 domain types with an identity held by no other |
| layered | 0.00 | 0.00 | persistence entities (mandatory, not fulfilled): 0 types with a persistence annotation<br>no own domain layer (mandatory, not fulfilled): a framework-free domain package exists<br>repositories (mandatory, not fulfilled): 0 repositories |

Reason: Best score, at least 0.60 and 0.05 ahead of the next profile.

## Rules

none

## Single assignments

| Class | Role | Details | Confidence | Evidence |
|---|---|---|---|---|
| `com.example.payment.application.port.in.PayCommand` | DOMAIN_COMMAND |  | high | SIGNATURE parameter of a use case; NAME_SUFFIX Command; PACKAGE application.port.in.. |
| `com.example.payment.application.port.in.PayUseCase` | APPLICATION_SERVICE |  | high | SIGNATURE single method; NAME_SUFFIX UseCase; TYPE_KIND interface; PACKAGE application.port.in.. |
| `com.example.payment.application.port.out.BankPort` | OUTBOUND_SERVICE |  | high | SUPERTYPE implemented by an adapter; NAME_SUFFIX Port; TYPE_KIND interface; PACKAGE application.port.out.. |
| `com.example.payment.domain.Payment` | AGGREGATE_ROOT | `identity: id` | high | DEPENDENCY identity field (id); PACKAGE domain.. |
| `com.example.payment.domain.PaymentId` | IDENTITY |  | high | SIGNATURE identity field (Payment); NAME_SUFFIX Id; TYPE_KIND record; PACKAGE domain.. |

## Scope and adapters

- Scope: `application..`, `domain..`
- Roles inherited by implementations: yes
- Adapter section: `apiModelPackage: api.rest.model`, `in.package: adapter.in..`, `out.package: adapter.out..`, `out.portPackage: application.port.out..`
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
