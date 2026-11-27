# Analysis of library-contexts

## Summary

| | |
|---|---|
| Application | library-contexts 1.0.0 |
| dddlens | ${dddlens.version} |
| Status | complete |
| Profile | hexagonal (determined) |
| Base package | `com.example.library` |
| Types in scope | 7 |
| with a role from the proposal | 5 |
| with a role from the code | 0 |
| without a role (open) | 2 |
| Files written | `../dddlens.yaml`, `analysis-report.md`, `analysis.json` |

## Profiles

| Profile | Score | Coverage | Characteristics |
|---|---|---|---|
| hexagonal | 0.71 | 0.71 | framework-free domain (mandatory, fulfilled): 6 types in catalogue.domain.., lending.domain.. without framework references<br>aggregate (mandatory, fulfilled): 1 domain types with an identity held by no other<br>ports (mandatory, fulfilled): 1 port interfaces outside the adapters |
| hexagonal-application | 0.00 | 0.63 | ports in both directions (mandatory, not fulfilled): 0 inbound and 1 outbound ports<br>adapters (mandatory, fulfilled): 1 types in the adapter packages<br>no aggregate (mandatory, not fulfilled): 1 domain types with an identity held by no other |
| layered | 0.00 | 0.00 | persistence entities (mandatory, not fulfilled): 0 types with a persistence annotation<br>no own domain layer (mandatory, not fulfilled): a framework-free domain package exists<br>repositories (mandatory, not fulfilled): 0 repositories |

Reason: Best score, at least 0.60 and 0.05 ahead of the next profile.

## Rules

none

## Single assignments

| Class | Role | Details | Confidence | Evidence |
|---|---|---|---|---|
| `com.example.library.catalogue.domain.Isbn` | VALUE_OBJECT |  | medium | TYPE_KIND record; PACKAGE catalogue.domain.. |
| `com.example.library.lending.application.PlacingOnHold` | APPLICATION_SERVICE |  | high | DEPENDENCY uses outbound ports; TYPE_KIND class; PACKAGE lending.application.. |
| `com.example.library.lending.domain.Patron` | AGGREGATE_ROOT | `identity: id` | high | SIGNATURE loaded and saved (Patrons); DEPENDENCY identity field (id); PACKAGE lending.domain.. |
| `com.example.library.lending.domain.PatronId` | IDENTITY |  | high | SIGNATURE identity field (Patron); NAME_SUFFIX Id; TYPE_KIND record; PACKAGE lending.domain.. |
| `com.example.library.lending.domain.Patrons` | REPOSITORY | `aggregate: Patron` | high | SIGNATURE loads and saves (Patron); TYPE_KIND interface; PACKAGE lending.domain.. |

## Scope and adapters

- Scope: `catalogue.domain..`, `lending.application..`, `lending.domain..`
- Roles inherited by implementations: no
- Adapter section: none
- Ignored packages: none

## Partitioning

| Bounded context | Pattern | Reason |
|---|---|---|
| catalogue | `catalogue..` | own layer packages: domain, infrastructure |
| lending | `lending..` | own layer packages: application, domain |

## Open

Types without a role:
- `com.example.library.catalogue.domain.Book`
- `com.example.library.catalogue.domain.Books`

Findings of the self-check:
- WARNING DDDLENS-103 com.example.library.catalogue.domain.Book has no role.
- WARNING DDDLENS-103 com.example.library.catalogue.domain.Books has no role.

## Next steps

- Check the rules and single assignments marked uncertain and the open types.
- Topic diagrams and flows (diagrams.topics, diagrams.aggregateFlows) are not proposed.
- Groups of outbound adapters (adapters.out.groups) are not proposed.
- Title and language of the output (output.title, output.language) are not proposed.
- Read and write relations (readsFrom, writesTo, projectionOf) are proposed only where the code shows them.
