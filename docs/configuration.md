# Configuration reference: `dddlens.yaml` (format version 1)

The single configuration file of an application. It holds project knowledge only: what the
[conventions](#conventions) do not cover, such as aggregates with their identity, exceptions to the rules of the
profile and the names of the parts. Class names and package patterns are relative to `basePackage` or fully qualified.
Package patterns use ArchUnit notation: `domain..` matches `domain` and all sub-packages, `..dto..` matches a `dto`
segment anywhere.

A first configuration can be proposed from the classes: `dddlens analyze` or the goal `dddlens:analyze`
([analysis.md](analysis.md)).

```yaml
version: 1                                  # required
basePackage: com.example.shop               # required; prefix of relative class names and patterns
profile: hexagonal                          # optional; profile whose rules hold (profileRules); default: recognised
conventions:                                # optional; every convention holds unless switched off here
  technicalPackages: false

scope:
  packages: [domain.., application..]       # required; types here must have a role (finding otherwise)
  ignorePackages: [..dto..]                 # optional; never assigned, never reported; mapper, error, … by convention
  ignoreClasses: [domain.error.ErrorCode]   # optional; e.g. technical enums

sources:                                    # optional; which role sources are read
  dlcMarkers: true                          # default true
  jmolecules: true                          # default true
  yaml: true                                # default true

heuristics:                                 # optional; all default false
  inheritRoleToSubtypes: false              # a subtype inherits the role (e.g. a handler from its use case)

rules:                                      # optional; pattern rules
  - id: records-are-values                  # optional; otherwise "rules[<index>]"
    package: domain..
    kind: record                            # class|interface|record|enum|abstract
    nameSuffix: Id                          # optional
    supertype: domain.Identifier            # optional
    role: IDENTITY
    priority: 10                            # default 0; the highest priority wins
  - id: legacy-helpers
    package: domain.legacy..
    role: IGNORE                            # exempts from "unassigned" and suppresses roles of rules with
                                            # lower priority; rules with higher priority still win

classes:                                    # optional; single assignments, win over rules
  - class: domain.Order
    role: AGGREGATE_ROOT
    identity: orderId                       # identity field, if not unique; may be a Long, String, UUID …
    identityOf: domain.Customer             # optional; shares the identity of another aggregate
  - class: application.port.out.OrderRepository
    role: REPOSITORY
    aggregate: domain.Order
  - class: application.model.OrderSummary
    role: READ_MODEL
    projectionOf: [domain.Order]            # edge <<projected from>> to the aggregate
  - class: application.port.out.OrderQueryPort
    role: OUTBOUND_SERVICE
    readsFrom: [domain.Order]               # edge <<reads from>>
    writesTo: []                            # edge <<writes to>>
  - class: application.port.in.PlaceOrderUseCase
    role: [APPLICATION_SERVICE, PRIMARY_PORT]   # at most one DDD and one hexagonal role
  - class: application.port.in.FindOrdersQuery
    role: DOMAIN_COMMAND
    query: true                             # shown as <<Query>>; reading: sequence diagram only with allUseCases
  - class: domain.OrderId
    role: IDENTITY
    valueType: java.util.UUID               # optional; otherwise the type of the only component or field
  - class: application.port.out.OrderLookup
    role: QUERY_HANDLER
    readModel: application.model.OrderSummary
  - class: domain.legacy.Helper
    role: IGNORE

adapters:                                   # optional; adapters in the model, the export and the diagrams
  apiModelPackage: api..rest.model          # generated API models
  in:
    package: adapter.in..                   # inbound adapters: role PRIMARY_ADAPTER or a field typed as
    exclude: []                             # application service / primary port; default adapter.in..
                                            # the profile hexagonal-application takes a class serving HTTP by an
                                            # annotation of its own or of a supertype (@Path, @RestController,
                                            # @Controller) outside the packages of the layers as PRIMARY_ADAPTER and
                                            # notes it (DDDLENS-153), unless this package covers it
  out:
    package: adapter.out..                  # outbound adapters: classes implementing a port of portPackage
    portPackage: application.port.out..     # defaults adapter.out.. and application..port.out.. (diagramDefaults)
    schema:
      liquibaseChangelogs: db/changelog     # optional; class-path directory with Liquibase changelogs
    groups:                                 # detail diagrams; adapters in no group go to "other"
      Order: [adapter.out.jpa.OrderPersistenceAdapter]
      Events: [adapter.out.messaging..]     # a package pattern takes the adapters below it that no class name places
                                            # an entry that places no outbound adapter is a finding (DDDLENS-104)

diagrams:
  overview: true                            # overview of the domain model
  perAggregate: true                        # one diagram per AGGREGATE_ROOT
  excludeAggregates: []                     # aggregates without a diagram of their own (e.g. shown in a topic)
  aggregateFlows:                           # additional flow targets per aggregate (read side)
    domain.Order: [application.model.OrderSummary]
  aggregateFlowsFrom:                       # flow sources per aggregate: where these types call on to
    domain.Order: [application.service.OrderSyncService]
  topics:                                   # topic diagrams
    Payment:
      flowsTo: [application.service.PaymentService, domain.service.PaymentPolicy]
      flowsFrom: []
  adapters: true                            # inbound/outbound overviews and details
  sequences: true                           # one sequence diagram per writing use case (inbound port or command)
  allUseCases: false                        # true: also reading use cases (query, QUERY_HANDLER)
  sequenceEntryPoints: []                   # further services; their public methods are the entry points
  perPartition: true                        # one domain diagram per declared part with aggregates
  perArea: true                             # without aggregates: one domain diagram per area of the domain
                                            # picture that a command and its use case lead to
  areaOverviewFrom: 40                      # without aggregates: from this many areas the overview shows the areas
                                            # as boxes with their dependencies, each leading to its area diagram;
                                            # the whole picture becomes <overview>-full; 0 keeps the whole picture

partitionKind: bounded-context              # optional; area (default) | subdomain | bounded-context
partitions:                                 # optional; parts of the application, see bounded-contexts.md
  - name: Ordering
    aggregates: [domain.Order]
  - name: Billing                           # without packages: ..billing.. (convention partitionPackages)
  - name: Order taking
    package: ordertaking                    # the segment, if it is not the name in lower case
  - name: Shared
    kind: shared-kernel
    packages: [domain.common..]
contextRelations:                           # optional; only with partitionKind: bounded-context
  - { from: Billing, to: Ordering, kind: customer-supplier }
foreignConcepts:                            # optional; types that belong to another system of the workspace
  - owner: payment
    types: [domain.PaymentId]

processes:                                  # optional; BPMN processes, see processes.md
  enabled: true                             # false reads no models
  workers: []                               # patterns of performers the code registers its own way
  deployments: []                           # configuration keys naming deployed models
  messages: []                              # message → channel or contract channel

output:
  formats: [nomnoml, plantuml, html, svg]   # the default; leave out svg for no images
  language: en                              # en|de; labels and report
  layout: TOP_DOWN                          # TOP_DOWN|AGGREGATES_LEFT; default of display.layout
  fileNames: default                        # default|legacy-de
  overviewName: overview                    # file name of the domain overview
  title: ""                                 # title of index.html and prefix of diagram titles
  reportName: report.md                     # file name of the assignment report
  modelExport: true                         # write model.json next to the report (default true)
  # With the format svg dddlens renders images itself, see docs/rendering.md:
  svg:
    sources: [plantuml, nomnoml]            # plantuml|nomnoml; which text forms become images; default both
    layout: graphviz                        # graphviz (WebAssembly, default)|smetana|graphviz-local
    background: white                       # white|transparent
    timeout: 60s                            # per diagram
    isolation: process                      # process (JVM of its own, default)|in-process
    cache: true                             # images of BPMN models from cache/bpmn of the central folder (--no-cache: off)
    versions: {}                            # optional: plantuml, nomnoml, graphviz
  page:                                     # diagram page with one image per diagram
    enabled: true                           # default with svg
    source: plantuml                        # plantuml|nomnoml, must be among svg.sources
    name: diagrams.md                       # legacy-de: diagramme.md

display:                                    # display options, see "Display options" below
  origin: both
  versions: both

layers:                                     # layers of package patterns, before the defaults
  - { package: shared.., name: Shared kernel, abbreviation: sk }

modules:                                    # abbreviations of modules, otherwise derived
  shop-adapter-in-web: web

mavenModules:                               # Maven modules as facts, see modules.md
  diagram: true
  check: true
  severity: warning                         # info|warning|error for DDDLENS-126 to 128
  layers: { shop-boot: configuration }      # domain|application|inbound|outbound|configuration
  libraryGroups: { com.example.messaging: messaging }
  domainAllowed: [ com.fasterxml.jackson.core:jackson-annotations ]
```

## Conventions

The conventions give what most applications have in common, so that the file names only what deviates. Each holds
unless the file switches it off under `conventions:`, e.g. `technicalPackages: false`. `dddlens config --effective`
shows the configuration of a run with the origin of each entry (file, convention, profile); the report has a section
_Conventions_ with what each decided and the entries of the file a convention covers; the web UI shows the same in
the tab _Effective_ of _Rules and parts_.

| Convention | What holds without an entry |
|---|---|
| `profileRules` | The rules of the architecture profile (`profile:` or the one recognised) give their roles to the types in scope that no other source decides; lowest precedence, below heuristics. A rule or single assignment that gives the same roles to the same types can be left out. |
| `technicalPackages` | Packages with a segment `mapper`, `error`, `security`, `logging`, `util`, `utils`, `config`, `problem`, `securitylogging`, `multitenancy`, `qualifier` or one the technologies name are ignored, if they hold types and no part has that name. The run adds the concrete package, e.g. `adapter.in.web.problem..`. |
| `nestedTypes` | A nested type without a role of its own is part of the type around it and needs none; records and enums of the domain stay for the profile, which takes them as values. |
| `partitionPackages` | A part without packages, aggregates, classes and modules gets the package of its name, `..<name>..` in lower case without blanks, `-` and `_`, before the layer (`application.billing.port.in`) or after it (`application.port.in.billing`). `package:` names another segment. |
| `partitionDerivation` | A type of the application or adapter side without part goes to the part whose domain types it uses; with several candidates to the declared common part. Otherwise its main subject decides: first what it returns (a use case returning `List<OrderSummary>` goes to the part of `OrderSummary`), then its name after a leading verb such as `Find` (`OrderSummary` goes to the part of the aggregate `Order` or of a part named `Orders`). Only parts the type is a candidate of count; a type using no part may go to any. A use case settled this way brings its query and its implementation. A tie settles nothing; the type stays without part and is reported as before. The report names the basis (_by what it returns_, _by its name_). |
| `aggregateFlows` | A read model or reading port with `projectionOf` or `readsFrom` of a single aggregate is drawn in the diagram of that aggregate without an entry under `diagrams.aggregateFlows`; a read model of several aggregates in the diagram of the one in its own part. |
| `adapterGroups` | An outbound adapter no group under `adapters.out.groups` names gets a detail diagram named after its aggregate: the aggregate of the persistence types it uses (as for `dataAccess`), else of what its ports manage, read and write; of several, the one of the part its ports belong to, then the one its name starts with. Declared groups come first; a derived group named like a declared one adds to it. An adapter without a single aggregate stays in _Others_. |
| `dataAccess` | A port without `readsFrom` and `writesTo` reads from and writes to the aggregates of the persistence types its adapters use. A persistence type belongs to the aggregate a mapper maps it to (its root or a part of it), else to the aggregate of the repository whose adapter uses it, else to the aggregate its name starts with (`OrderLineEntity` → `Order`). Methods named like a change (`create…`, `update…`, `delete…`, `save…` …) write, the others read. A read model without `projectionOf` is projected from the aggregates its fields name: a field named like the identity field of an aggregate (`orderId`, `orderIds`), a field whose type is part of an aggregate, and the sources of a read model it holds. Adapters inheriting the role of a port inherit its links. A type that declares links keeps them; an entry the convention gives the same way can be left out. |
| `diagramDefaults` | With a section `adapters`, the adapter diagrams and the sequences are on, and the adapters lie in `adapter.in..` and `adapter.out..` with their ports in `application..port.out..`; `adapters: {}` is enough. |
| `handovers` | A table one use case adds entries to and another reads and consumes before it writes on is a handover between them; handovers chain into paths to the channels, whose first use cases are the triggers of the channel. A table of an aggregate the reader writes is none. `tables.<name>.handover` switches it on or off for one table ([events.md](events.md#handovers-over-tables)). |

The analysis writes only what deviates from the conventions: `profile: <name>` instead of the rules of the profile,
no technical packages, no defaults of the diagrams and the adapters ([analysis.md](analysis.md)).

## Sequence diagrams

With `diagrams.sequences`, every writing use case gets a sequence diagram. Use cases are the interfaces with the role
`PRIMARY_PORT` or `APPLICATION_SERVICE` and their public methods, drawn from their implementation, whatever these
methods take: a command, a query, plain values or nothing; in addition every application service class with a public
method taking a command. An application without such interfaces, as many layered applications, offers its use cases
through its application service classes: then each of them that no other service calls is a use case with its public
methods. Whether a use case reads is decided as for the use case views
([use-case-views.md](use-case-views.md#reading-or-writing-use-cases)): it reads with a query (`query: true`), as a
`QUERY_HANDLER` or when it reaches only reading accesses; every other use case writes. `allUseCases: true` draws the reading use cases as well, e.g. for a backend for frontend that only reads.
`sequenceEntryPoints` adds further services.

## Use case views

`diagrams.useCases` (default `true`) draws one view per use case with everything it touches, from its callers to
tables, external systems and channels; `false` switches them off. The detailed form selects the use cases
(`select: all | writing`, `include`, `exclude`) and the size above which a layer is condensed
(`maxParticipantsPerLayer`, default 15). `access` sets whether a method of a port reads, writes or does not use its
tables (`read`, `write`, `none`, with exceptions per table under `tables`), instead of the access derived from the
names. Their display options are set under `display.useCases`. See
[use-case-views.md](use-case-views.md).

## Maven modules

`mavenModules` controls the facts dddlens takes from the Maven modules of an application: the module diagram, the
check of the direction of the dependencies (`DDDLENS-126` to `130`), the layer of single modules and further groups of
libraries. It only has an effect with at least two analysed modules. See [modules.md](modules.md).

## Documentation pages

`output.documentation` writes an architecture page of the application next to handwritten documentation, in Markdown
or AsciiDoc, into a folder below the output folder; off by default. See
[documentation-pages.md](documentation-pages.md).

## Display options

The section `display` sets how diagrams look, on three levels; for every option the most specific level wins:

1. directly in `display`: all diagrams,
2. `display.domain`, `display.adapters`, `display.sequences`: one kind of diagram,
3. `display.diagrams.<identifier>`: one diagram, by its identifier (the file name without extension, see
   [File names](#file-names)).

```yaml
display:
  legend: false                 # no legend in general ...
  domain:
    legend: true                # ... but in the domain diagrams
    fields: false
  adapters:
    methods: false
  diagrams:
    aggregate-Order: { legend: false, layout: AGGREGATES_LEFT }
```

| Option | Values | Default | Applies to |
|---|---|---|---|
| `legend` | `true`, `false` | `true` | all kinds |
| `legendLayout` | `horizontal` (sections side by side), `vertical` | `horizontal` | all kinds |
| `fields` | `true`, `false` | `true`; `false` in the domain overview | `domain`, `adapters` |
| `methods` | `true`, `false` | `true`; `false` in the domain overview | `domain`, `adapters` |
| `layout` | `TOP_DOWN`, `AGGREGATES_LEFT` | `output.layout`, else `TOP_DOWN` | `domain` |
| `origin` | `none`, `layer`, `module`, `both`, `context`, `all` | `both` | all kinds |
| `versions` | `none`, `project`, `dddlens`, `both` | `both` | all kinds |

- The domain overview shows only the class names by default: it shows how the parts hang together, the diagrams
  per aggregate or area show the members. `display.diagrams.overview: { fields: true, methods: true }` brings them
  back.
- An option set directly in `display` that does not apply to a kind has no effect there; set for that kind or one of
  its diagrams, it is an error (`DDDLENS-001`). Unknown options and values are errors with line, column and the
  allowed values. `output.layout` and `display.layout` with different values are an error.
- A `display.diagrams` entry whose identifier matches no diagram of the run is the warning `DDDLENS-112`.
- **Origin**: an abbreviation of layer and module in front of every class name, e.g. `⟦in:aiw⟧ PlaceOrderUseCase`;
  the legend explains it. The abbreviation stands in `⟦` and `⟧`, so that it differs from square brackets in names, which nomnoml shows escaped. A simple name shared by
  types of different origin gets none. `context` shows the abbreviation of the declared part of the application,
  `all` layer, module and part (`⟦d:sc:bil⟧ Invoice`); without declared parts `context` shows nothing and `all` the
  same as `both`.
- **Versions**: a small footer `<application> <version> · dddlens <version>` (PlantUML `right footer`; in nomnoml a
  comment line `// versions: …` at the top, shown below the diagram on the HTML page). The goal `dddlens:diagram`
  takes artifact id and version of the project, a workspace run name and version of the application; the API without
  them names only dddlens. The footer is independent of the legend.
- The legend has sections in a fixed order: roles, layers (in the order of the architecture), modules (by name), only
  with what the diagram uses; with roles only it looks as before. Sections with more than 8 entries continue in a
  further column.
- **Unchanged outputs**: with `display: { origin: none, versions: none }` the diagrams are byte for byte those of
  dddlens before the display options (only `model.json` has the new fields). Use it if you keep rendered diagrams
  under version control and do not want every new dddlens version to change them.

### Layers and modules

The layer of a type follows from its package below `basePackage`: `domain..` Domain (`d`), `application..`
Application (`app`), `application.port.in..` Inbound port (`in`), `application.port.out..` Outbound port (`out`),
`adapter.in..` Inbound adapter (`a.in`), `adapter.out..` Outbound adapter (`a.out`); the most specific pattern wins.
Other packages give their first segment as layer and abbreviation. A type directly in or outside the base package has
no layer. `layers` sets further layers; they win over the defaults, and two of the same specificity with different
layers are an error.

The module is the archive a type was read from, without version and extension (`shop-application-1.0.jar` →
`shop-application`), or the build module of a class directory (`…/shop-domain/target/classes` → `shop-domain`). Its
abbreviation is the initials of the name without the segments all modules share (`shop-adapter-in-web` → `aiw`; a
single remaining segment gives its first three letters), made unique with `2`, `3`; `modules` sets it.

## Roles

| Family | Roles |
|---|---|
| DDD | `AGGREGATE_ROOT`, `ENTITY`, `VALUE_OBJECT`, `IDENTITY`, `DOMAIN_EVENT`, `REPOSITORY`, `DOMAIN_SERVICE`, `APPLICATION_SERVICE`, `DOMAIN_COMMAND`, `READ_MODEL`, `QUERY_HANDLER`, `OUTBOUND_SERVICE`, `APPLICATION_MODEL` |
| Hexagonal | `PORT`, `PRIMARY_PORT` (alias `IN_PORT`), `SECONDARY_PORT` (`OUT_PORT`), `PRIMARY_ADAPTER` (`IN_ADAPTER`), `SECONDARY_ADAPTER` (`OUT_ADAPTER`) |
| None | `IGNORE` |

`APPLICATION_MODEL` marks data types of the application layer, e.g. results of commands or data assembled from other
systems. DomainLifeCycles has no marker for it: it is never woven, frames of its own show it in the domain picture of
applications without aggregates; with aggregates it appears only in the report and the adapter diagrams. A read model
is a projection of the own domain and stands outside the frames.

Enums need no role and are never woven: DomainLifeCycles shows them as enums, the data model shows the enums its
types use.

## Rules

- Unknown keys, unknown roles and missing required keys are errors with line and column.
- `version` other than 1 is an error.
- Precedence: DomainLifeCycles markers > jMolecules > `classes` > `rules` (by `priority`). A contradiction between
  code and YAML is a warning `DDDLENS-101`, an error in strict mode.
- `output.directory` is accepted but not used by the accesses: in the goal `dddlens:diagram` its parameter
  `outputDirectory` decides, in a workspace run (command line, goal `dddlens:workspace`) the key `output` of the
  application in the workspace file or its default `<name>/` next to the workspace file
  ([workspace.md](workspace.md)).

## File names

| Diagram | `default` | `legacy-de` |
|---|---|---|
| domain overview; without aggregates the domain picture | `domain/<overviewName>` | `domaene/<overviewName>` |
| aggregate | `domain/aggregate-<Name>` | `domaene/aggregat-<Name>` |
| topic | `domain/topic-<Name>` | `domaene/thema-<Name>` |
| declared part | `domain/area-<Name>`, `subdomain-<Name>`, `context-<Name>` | `domaene/bereich-<Name>`, `subdomaene-<Name>`, `kontext-<Name>` |
| area of the domain picture without aggregates | `domain/area-<Root>` | `domaene/bereich-<Root>` |
| inbound adapters | `adapter-in/adapter-in-overview`, `adapter-in-<Adapter>` | `adapter-in/adapter-in-uebersicht`, … |
| outbound adapters | `adapter-out/adapter-out-overview`, `adapter-out-<Group>` | `adapter-out/adapter-out-uebersicht`, … |
| sequences | `sequences/sequence-<Service>.puml` | `sequenzen/sequenz-<Service>.puml` |
| report | `report.md` | `rollenbericht.md` |
