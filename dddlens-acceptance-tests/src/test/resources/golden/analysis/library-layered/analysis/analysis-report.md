# Analysis of library-layered

## Summary

| | |
|---|---|
| Application | library-layered 1.0.0 |
| dddlens | ${dddlens.version} |
| Status | complete |
| Profile | layered (determined) |
| Base package | `com.example.library` |
| Types in scope | 9 |
| with a role from the proposal | 9 |
| with a role from the code | 0 |
| without a role (open) | 0 |
| Files written | `../dddlens.yaml`, `analysis-report.md`, `analysis.json` |

## Profiles

| Profile | Score | Coverage | Characteristics |
|---|---|---|---|
| layered | 1.00 | 1.00 | persistence entities (mandatory, fulfilled): 3 types with a persistence annotation<br>no own domain layer (mandatory, fulfilled): the entities serve as domain model<br>repositories (mandatory, fulfilled): 2 repositories |
| hexagonal-application | 0.07 | 0.20 | ports in both directions (mandatory, not fulfilled): 0 inbound and 0 outbound ports<br>adapters (mandatory, not fulfilled): 0 types in the adapter packages<br>no aggregate (mandatory, fulfilled): 0 domain types with an identity held by no other |
| hexagonal | 0.00 | 0.20 | framework-free domain (mandatory, not fulfilled): 5 types in model.. with framework references<br>aggregate (mandatory, not fulfilled): 0 domain types with an identity held by no other<br>ports (mandatory, not fulfilled): 0 port interfaces outside the adapters |

Reason: Best score, at least 0.60 and 0.05 ahead of the next profile.

## Rules

| Id | Pattern | Role | Priority | Matches | Confidence | Evidence |
|---|---|---|---|---|---|---|
| `application-services` | `service.. class` | APPLICATION_SERVICE | 0 | 2: CatalogService, LendingService | high | DEPENDENCY uses repositories; TYPE_KIND class |
| `ignored` | `web.. record` | IGNORE | 0 | 2: BookDto, LoanRequest | medium | TYPE_KIND record |

## Single assignments

| Class | Role | Details | Confidence | Evidence |
|---|---|---|---|---|
| `com.example.library.model.Book` | AGGREGATE_ROOT | `identity: isbn` | high | ANNOTATION Entity; SIGNATURE stored by (BookRepository) |
| `com.example.library.model.Copy` | ENTITY | `identity: id` | high | ANNOTATION Entity; DEPENDENCY owned (Book) |
| `com.example.library.model.Loan` | AGGREGATE_ROOT | `identity: id` | high | ANNOTATION Entity; SIGNATURE stored by (LoanRepository) |
| `com.example.library.model.LoanId` | IDENTITY |  | high | ANNOTATION Embeddable; SIGNATURE embedded id; SIGNATURE embedded in (Loan) |
| `com.example.library.model.Period` | VALUE_OBJECT |  | high | ANNOTATION Embeddable; SIGNATURE embedded in (Loan) |
| `com.example.library.repository.BookRepository` | REPOSITORY | `aggregate: Book` | high | SIGNATURE stores (Book); NAME_SUFFIX Repository |
| `com.example.library.repository.LoanRepository` | REPOSITORY | `aggregate: Loan` | high | SIGNATURE stores (Loan); NAME_SUFFIX Repository |
| `com.example.library.web.BookController` | PRIMARY_ADAPTER |  | high | ANNOTATION inbound interface; TYPE_KIND class |

## Scope and adapters

- Scope: `model..`, `repository..`, `service..`
- Roles inherited by implementations: no
- Adapter section: `in.package: web..`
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
