# Parts of an application: bounded contexts, subdomains and areas

An application is one bounded context of the system by default: the context map draws it as one box. Larger
applications are divided further. dddlens shows these parts once they are declared in `dddlens.yaml`. It never
guesses them from the code.

## Declaration

```yaml
partitionKind: bounded-context        # area (default) | subdomain | bounded-context
partitions:
  - name: Ordering
    description: Orders and their lines
    aggregates: [domain.Order]
  - name: Billing
    aggregates: [domain.Invoice]
    classes: [application.port.out.PaymentPort]
  - name: Shared
    kind: shared-kernel
    packages: [domain.common..]

contextRelations:                     # only with partitionKind: bounded-context
  - { from: Billing, to: Ordering, kind: customer-supplier }

diagrams:
  perPartition: true                  # default true; perBoundedContext is the same

display:
  origin: all                         # none | layer | module | both | context | all
```

| Key | Meaning |
|---|---|
| `partitionKind` | what the parts are; the same for all parts of an application |
| `partitions[].name` | unique name; letters (also umlauts), digits, blanks and `._-()` |
| `…description` | text for report and documentation |
| `…kind` | `shared-kernel` for the common part the others may use |
| `…abbreviation` | abbreviation in diagrams; default: the first three letters of one word, the initials of several |
| `…classification` | `core`, `supporting` or `generic`; otherwise the classification of the application |
| `…packages` | package patterns relative to `basePackage` |
| `…aggregates` | aggregate roots: everything in their frame and their use cases belong to the part |
| `…classes` | single classes; they take precedence over aggregates, modules and packages |
| `…modules` | Maven modules whose types belong to the part ([modules.md](modules.md)); after aggregates, before packages |
| `contextRelations[]` | declared kind of a relationship between two parts (`from` is downstream) |

### Which type belongs where

1. A class named under `classes`; a use case named there brings its commands and the use cases it implements or
   that implement it.
2. The frame of a named aggregate: the root and its entities, values, identities and domain events reached through
   its fields or as subtypes, up to the next aggregate root and not into the identity of another aggregate. Then the
   repositories that manage the aggregate and the ports that read or write it, the read models projected from it,
   and the use cases and application services that use such a repository directly, with their commands and the use
   cases they implement or that implement them. A port that reads or writes several declared aggregates belongs to
   all their parts and is no evidence for the use cases using it; name it, or them, under `classes`. Domain services
   belong to the part of the types they use, if that part is unambiguous.
3. A Maven module named under `modules` that the type stems from.
4. The most specific matching package pattern.

A type that would belong to several parts on its highest level belongs to the common part, if one of its candidates is
common. Otherwise it stays without part. Considered are types in scope with a role of the domain model or a port.
Adapters and enums need no part.

| Case | Result |
|---|---|
| type without any part | `DDDLENS-119` (warning; strict: error) |
| type of several parts | `DDDLENS-118` (warning; strict: error), naming the parts |
| part without type | `DDDLENS-124` (warning) |
| two parts use each other | `DDDLENS-120` (note) |
| declared relationship not backed by the code | `DDDLENS-125` (note) |
| unknown type, no aggregate root, an aggregate in two parts, `aggregates` without aggregates, unknown key or value | `DDDLENS-001` with line and column |

## Relationships between the parts

Every use of a type of one part by a type of another is evidence: fields, parameter and return types, calls,
supertypes and the references in role details. dddlens derives one relationship per pair of parts from this
evidence, downstream to upstream. Uses of the common part make a shared kernel. A declared kind applies to its pair.
The report names the first ten uses of each relationship and their total.

## Outputs

- **Domain diagram per part** (`domain/area-<name>`, `domain/subdomain-<name>`, `domain/context-<name>`; in the German
  naming scheme `domaene/bereich-…`, `subdomaene-…`, `kontext-…`) for parts with aggregates. The diagram shows the
  aggregates of the part and the types of other parts they use.
- **Origin** with `display.origin: context` or `all`: the abbreviation of the part in front of each class name, e.g.
  `⟦d:sc:bil⟧ Invoice`, and a legend section with the parts.
- **Report**: a column with the part and its basis per type, a section per part with aggregates, use cases and
  relationships.
- **Model export**: `partitionKind`, `partitions[]` and `types[].partition`.

The domain overview gets no frame per part, because the diagram library connects outer types with the frame of an
aggregate only, and a further frame would turn these edges into duplicate boxes.

Without `partitions` all outputs of an application stay as before.

## In the system overview

Only parts of the kind `bounded-context` are bounded contexts of the system. An application with several of them is
drawn as a frame with a box per bounded context and the relationships between them. A connection to another system
starts or ends at the bounded context of its client or interface if that is unambiguous:

- the client side uses the bounded contexts of the ports its adapter implements,
- the interface side uses the bounded contexts of the use cases its adapter calls.

In nomnoml these connections end at the frame, because nomnoml cannot connect a box inside a frame with a box
outside. In PlantUML they end at the bounded context. Areas and subdomains stay inside their application.

## Concepts of other systems

```yaml
foreignConcepts:
  - owner: payment                    # system of the workspace
    types: [domain.PaymentId]
    description: identifier issued by the payment system
```

A type of the application that uses a declared type is evidence of a conceptual dependency on its owner, even
without a call. The context map draws it as `uses concepts`. The report and `system.json`
(`conceptualRelations[]`) name the using types. A declared type nobody uses is reported as `DDDLENS-121`. An owner
that is no system of the workspace is a finding of the system overview.

## Classification and planned systems

The workspace file may classify applications and external systems (`classification: core | supporting | generic`)
and mark external systems as planned (`status: planned`). See [workspace.md](workspace.md).
