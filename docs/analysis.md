# Analysis: proposing the configuration

Writing the first `dddlens.yaml` of an application takes time: Which package holds the aggregates? Which interfaces
are ports? `dddlens analyze` reads the classes, recognises the architecture style and proposes a configuration that
a normal run accepts. The proposal comes with a report that justifies every rule, so that it is checked rather than
written.

The analysis never changes an existing configuration. With one in place it writes its proposal next to the report and
names every type whose role would differ.

## Calls

```text
dddlens analyze [<workspace-file>] [<application>...] [options]
mvn de.kimmlingen.dddlens:dddlens-maven-plugin:analyze [-Ddddlens.profile=…] [-Ddddlens.basePackage=…]
```

The command line analyses the applications of a workspace file ([workspace.md](workspace.md)); it builds and
resolves them like `dddlens run`. Without names it analyses all applications. A missing configuration is no error:
it is what the analysis writes.

| Option | Default | Meaning |
|---|---|---|
| `--profile <name>` | recognised | architecture profile: `hexagonal`, `hexagonal-application` or `layered` |
| `--base-package <package>` | recognised | base package; only with one application |
| `--language <en\|de>` | `en` | language of report and comments |
| `--no-build`, `--build-timeout`, `--local-repository`, `--settings`, `-v` | as `run` | build and resolution |

Exit codes: `0` all applications analysed completely, `1` at least one failed, `2` invalid input (workspace file,
unknown application or profile, base package not determinable), `3` none failed but at least one partial proposal.
`1` takes precedence over `3`.

The goal `analyze` works on one project and is bound to no phase. It analyses the classes and dependencies like the
goal `diagram`. Parameters: `configFile` (`dddlens.config`, default `${project.basedir}/dddlens.yaml`),
`outputDirectory` (`dddlens.outputDirectory`), `profile`, `basePackage`, `language` and `failOnPartial`
(`dddlens.failOnPartial`, default `false`): a partial proposal is a warning, with `failOnPartial` the build fails.

## Files

```text
<where the run looks for the configuration>/dddlens.yaml   # only if there was none
<output directory>/analysis/
├── analysis-report.md                                    # always
├── analysis.json                                         # always
└── dddlens.proposed.yaml                                 # only if a configuration existed
```

The configuration goes where a later run looks for it: `config` of the application in the workspace file or
`<name>/dddlens.yaml` next to it; for the goal `configFile`. A proposal file of an earlier analysis is removed when the
configuration is written directly. The folder `analysis` is not touched by a normal run.

The written configuration has the usual format ([configuration.md](configuration.md)), with a header, a comment per
section and the comment `uncertain, see analysis-report.md` at rules and classes that rest on weak evidence. It holds
only what deviates from the [conventions](configuration.md#conventions): `profile: <name>` instead of the rules and
single assignments of the profile, no technical packages to ignore, no diagram switches and adapter packages the
defaults give, no packages of parts that follow their name. With an existing configuration the report names its
entries a convention covers (_Entries that can be left out_).

## How the analysis works

1. **Types.** The analysis reads the classes once. The base package is the longest package that holds at least 90 %
   of the types; if there is none, `--base-package` is needed. Types whose role comes from the code (DLC markers,
   jMolecules) get no proposal.
2. **Profile.** Every architecture profile rates the application: the share of types in its scope it can give a
   role (coverage) times the share of its mandatory characteristics that are fulfilled; an excluding characteristic
   that is not fulfilled gives `0`. The best profile is taken if it reaches 0.60 and lies 0.05 ahead of the next one.
   Otherwise the proposal is *partial*: the best profile still applies, but only roles with high confidence are
   taken over. A profile given with `--profile` always wins.
3. **Roles.** The chosen profile proposes a role per type, with the evidence it rests on.
4. **Rules.** Similar candidates become one pattern rule – package, kind, name ending, supertype, as in hand-written
   files – that matches no type of another role; a more special rule inside a general one gets a higher priority.
   Candidates with details (identity, managed aggregate) stay single assignments.
5. **Self-check.** The proposal is evaluated with the same flow as a later run. Its findings and the types left
   without role appear in the report under *Open*.
6. **Comparison.** With an existing configuration, both are evaluated, and the report gives the agreement: the share
   of types with the same pair of DDD and hexagonal role. Ignored and without role count as values of their own;
   different details (such as another identity field) are listed apart.

### Confidence

| Confidence | Evidence |
|---|---|
| high | a structural sign (annotation, supertype, signature, dependency) and a further one |
| medium | two signs without a structural one, e.g. package and name ending |
| low | a single sign; the rule is marked `uncertain` |

In an application of several Maven modules the module of a type adds two signs ([modules.md](modules.md)):
`MODULE_NAME`, the name of the module (weak, e.g. `order-domain`), and `MODULE_LIBRARY`, its libraries (strong: a web
framework for inbound adapters; persistence, messaging or HTTP clients for outbound adapters; no framework in a module
all others depend on for the domain). A sign against the layer of the proposed role stands beside the others with
`suggests …` and lowers the confidence by one step. Where the package of a type names no layer, the profiles take
the layer its module suggests, so that an application cut into modules but not into layer packages is recognised.

## Profiles

### `hexagonal` – hexagonal with domain model

Fits when there is a domain package (`domain`, `model`, `core`) free of frameworks (DDD markers allowed), at least one
aggregate and port interfaces. Scope: domain and application; adapters get their roles from the ports they implement
(`inheritRoleToSubtypes`). An HTTP class next to the layers, e.g. in `web` beside `model` and `application`, gives
`adapters.in.package` (`web..`); it gets no role and stays out of the scope.

| Evidence | Role |
|---|---|
| record in the domain ending with `Id` | `IDENTITY` |
| domain type with its own identity field that no other such type holds | `AGGREGATE_ROOT` with `identity` |
| domain type with identity field held by another | `ENTITY` |
| record or class ending with `Event` or a past participle (`OrderPlaced`) | `DOMAIN_EVENT` |
| other records in the domain, interfaces implemented by records only | `VALUE_OBJECT` |
| class in the domain without state or ending with `Service` | `DOMAIN_SERVICE` |
| interface that loads and saves an aggregate, or ending with `Repository` and taking or returning it | `REPOSITORY` with `aggregate` |
| interface ending with `UseCase` or with one method in an inbound package | `APPLICATION_SERVICE` |
| parameter of a use case or service ending with `Command` or `Query` | `DOMAIN_COMMAND` (with `query`) |
| other interfaces of the outbound side (`Port`, outbound package, implemented by an adapter) | `OUTBOUND_SERVICE` with use case interfaces, otherwise `SECONDARY_PORT` |
| class of the application that uses ports, ends with `Service` or lies stateless in a service package | `APPLICATION_SERVICE` |
| data type returned by a reading port (`Query`, `Read`, `Finder`, `Lookup`, `Search`) or ending with `Projection`, `View`, `ReadModel` | `READ_MODEL` |
| other records of the application and types of a model package | `APPLICATION_MODEL` |

### `hexagonal-application` – hexagonal without domain model

For services that import, pass on or combine data: inbound and outbound ports, adapters, no aggregate. Scope:
application, adapters and a domain package of values if there is one. The model package is treated as a whole:
every type is `APPLICATION_MODEL`, except records ending with `Id` (`VALUE_OBJECT`), commands, read models as above
and helpers (`Builder`, `Utils`, … – ignored). Use cases are `APPLICATION_SERVICE` and `PRIMARY_PORT`, their
implementations `APPLICATION_SERVICE`, outbound ports `SECONDARY_PORT`. Adapters with an inbound annotation (JAX-RS,
Spring web, picocli, Maven) or a field of a use case are `PRIMARY_ADAPTER`, those implementing an outbound port
`SECONDARY_ADAPTER`; other adapter types are ignored. An HTTP class outside the packages of the layers is a
`PRIMARY_ADAPTER` too, and its root package (e.g. `web..`) goes into the proposed scope; the scope can be narrowed by
hand in `dddlens.yaml`, e.g. to `web.controllers..`.

### `layered` – layers with persistence entities as domain model

Fits when there are persistence entities (`jakarta.persistence` or `javax.persistence`) and no framework-free
domain package.

| Evidence | Role |
|---|---|
| `@Entity` that no other entity owns (`cascade` with `ALL` or `REMOVE`, `orphanRemoval`) and that a repository stores | `AGGREGATE_ROOT` with the `@Id` or `@EmbeddedId` field as `identity` |
| owned `@Entity` | `ENTITY` with `identity` |
| `@Embeddable` used as `@EmbeddedId` | `IDENTITY` |
| other `@Embeddable` | `VALUE_OBJECT` |
| type ending with `Repository` or extending one, storing an entity | `REPOSITORY` with `aggregate` |
| class ending with `Service` or annotated as service, using repositories | `APPLICATION_SERVICE` |
| class with an inbound annotation | `PRIMARY_ADAPTER` |
| record or class ending with `Dto`, `Request`, `Response` | ignored |

An identity field of a JDK type such as `Long` or `UUID` is accepted because the configuration names it explicitly
([configuration.md](configuration.md)).

### In all profiles

Annotations, exceptions, mappers and types in packages `dto`, `error`, `exception`, `util`, `helper` and `mapper`
get no role; nor do types nested in services and helpers in service packages.

## Report and export

`analysis-report.md` has these sections: *Summary* (application, status, profile, base package, types in scope with
role from the proposal, from the code and open, files written), *Profiles* (score, coverage and characteristics of
every profile, reason of the choice), *Rules* and *Single assignments* (pattern, role, priority, matches, confidence,
evidence), *Scope and adapters*, *Partitioning* (proposed bounded contexts with their reason, or why there are
none), *Open* (types without role, findings of the self-check), *Deviations* (only with an
existing configuration) and *Next steps* (what the analysis does not propose: topic diagrams, groups of adapters,
title and language, read and write relations).

`analysis.json` holds the same content for tools, independent of the language, with format version 1; lists are
sorted, type names qualified, paths relative to the folder `analysis`, numbers with at most three decimals.

## Frontends

The analysis of a workspace also looks for frontends (Angular) below the folder of the workspace file and the project
folders of the applications. For each one the workspace file does not name yet, the summary ends with the proposed
entry: its folder, the descriptions of interfaces its client generators read and the prefixes of its proxy
configuration with the application whose HTTP port they name. The workspace file stays unchanged; see
[frontends.md](frontends.md#workspace).

```text
Frontends not in the workspace file yet - proposed entries:
frontends:
  - name: shop-web    # angular
    directory: ../shop-web
    apis:
      - api/orders-api.yaml
    prefixes:
      - { prefix: /api/orders-service, application: order-service, rewrite: "" }
```

## Bounded contexts

When the Maven modules are cut by subject ([modules.md](modules.md)), the analysis proposes the parts from them: one
bounded context per module or aggregating module that holds a subject and a shared kernel (`kind: shared-kernel`) per
module the subjects share, each with `modules: […]` and its reason. The name of a part is the name of its module
without endings of aggregating modules (`-modules`, `-parent` …) and without the prefix all modules share, e.g.
`shop-catalog` becomes `catalog`. When the configuration declares parts, the report names modules of a subject that
the declared parts split up or leave out. Otherwise the packages decide:

When at least two packages directly below the base package have layer packages of their own (`domain`, `model`,
`application`, `infrastructure`, `adapter`, `web`, `rest`, `persistence`, `config` …), the analysis proposes them as
bounded contexts: the proposed `dddlens.yaml` gets `partitionKind: bounded-context` and one entry under `partitions`
per package, each with its reason as comment; the report lists them in the section *Partitioning*, `analysis.json`
under `partitions`. An application cut by layers first, whose packages below the base package are layers themselves,
or one cut by aggregates only gets no proposal; the report says why. The proposal only goes into the analysis: a
normal run takes parts from the configuration alone ([bounded-contexts.md](bounded-contexts.md)). When the existing
configuration declares parts, they stay; the report names the differences. Packages that hold technical
infrastructure or a web user interface with layer packages of their own are proposed as well; check the proposal.

## Limits

- From classes the project must be built; from sources ([sources.md](sources.md)) it need not, but types generated
  during the build are missing.
- Topic diagrams, flows, groups of outbound adapters and layers are not proposed. Parts are proposed only as bounded
  contexts, see below.
- The profiles recognise common patterns. A rule that rests on a single sign is marked uncertain and should be
  checked first; the agreement with a hand-written file tells how close the proposal comes.
- Further profiles can be added as adapters of `ArchitectureProfilePort` and passed to `DddlensRunner`.
