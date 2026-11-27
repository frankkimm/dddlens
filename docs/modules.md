# Maven modules as architecture facts

An application cut into Maven modules by layer (`order-domain`, `order-application`, `order-adapter-web`, …) states
its architecture twice: in the roles of its types and in the dependencies of its modules. dddlens reads both and
compares them. Everything here applies only when at least two analysed modules are found; with one module (or
without Maven), reports, diagrams and exports stay as they were.

## Where the facts come from

- **Modules.** Each analysed entry is a module: `<module>/target/classes` is named after the module folder, an
  archive after its file name without version.
- **Dependencies.** dddlens reads the POM next to the entry: `<module>/pom.xml` for a class folder, the `.pom` next to
  an archive, otherwise `META-INF/maven/…/pom.xml` inside it. Parents and BOMs are not resolved: the scopes `test` and
  `import` are left out, a missing `groupId` comes from the parent, `${project.*}` and properties of the POM are
  replaced. A dependency on another analysed module is a module dependency; one with the `groupId` of an analysed
  module is a module that was not analysed; everything else is a library.
- **Library groups.** Each library falls into a group by the longest matching prefix of `groupId` or
  `groupId:artifactId`: `WEB`, `PERSISTENCE`, `MESSAGING`, `HTTP_CLIENT`, `FRAMEWORK`, `SERIALIZATION`, `MAPPING`, or
  `OTHER` (the JDK, jMolecules, Lombok, helpers). `mavenModules.libraryGroups` adds prefixes.

## Layer of a module

The layer follows from the types with a role: domain roles count for `DOMAIN`, ports, services and models of the
application for `APPLICATION`, primary adapters for `INBOUND_ADAPTER`, secondary adapters for `OUTBOUND_ADAPTER`.
Recognised adapters and persistence entities of the adapter model count as well, also without a role. A layer with
at least 60 % of these types is the layer of the module; otherwise the module is `MIXED`, and without such types
`UNDETERMINED`. `mavenModules.layers` sets the layer of a module directly, e.g. `configuration` for the module that
wires the application. A module with types of domain, application and adapters (inbound and outbound count as
one) is listed as a *possible part*: it may be cut by subject rather than by layer.

## Cut by subject

Many projects cut their modules by subject (`billing`, `shipping`, `catalog`), each with its own domain and adapters.
dddlens tells such a cut from the modules:

- A module holds a subject when its types with a role stem from domain, application and adapters (inbound and
  outbound count as one) and its name names no layer: none of its parts between `-`, `_` and `.` is `domain`, `model`,
  `application`, `app`, `usecase`, `adapter`, `infrastructure`, `infra`, `persistence`, `web`, `rest`, `api`, `jpa`,
  `db`, `jdbc`, `listener`, `event`, `starter`, `boot`, `bootstrap` or `config` (also in the plural), nor does it contain
  `use-case`. `core` counts as a subject, as it is used for both.
- An aggregating module (packaging `pom`, naming modules under `modules`) holds a subject the same way when the analysed
  modules below it together have the three layers and its own name names no layer. It also holds one when the names
  of its modules name at least two of these layers, as projects cut this way often keep their use cases in the domain
  module, e.g. `sales/catalog` with `catalog-domain`, `catalog-jdbc` and `catalog-spring-boot-starter`. Besides the
  words above, `jdbc` names the outbound adapters, `listener(s)` the inbound ones, `event(s)` the domain, `starter` the
  configuration and `use-case(s)` the application. The nearest aggregating module above a module counts, not the one
  of the whole project. An aggregating module over modules that hold a subject each is none of its own; its modules
  count one by one.
- From two subjects on the application is cut by subject. A module or aggregating module without a subject that at
  least two subjects depend on is shared, e.g. `common`.

A mixed module that holds a subject is then no finding `DDDLENS-130`; mixed modules outside the subjects and modules
with a layer in their name stay findings. The report lists the cut in the section *Cut by subject*, the export under
`modules.cut`. The analysis proposes one part per subject and a shared kernel per shared unit
([analysis.md](analysis.md)); parts are declared with `modules` ([bounded-contexts.md](bounded-contexts.md)). An
application cut by layer keeps its outputs as before.

## Checks

| Code | Finding | Default |
|---|---|---|
| `DDDLENS-126` | A module depends on one further out, e.g. the domain on an adapter. | warning |
| `DDDLENS-127` | Two adapter modules depend on each other. | warning |
| `DDDLENS-128` | The domain module uses a library of a group other than `OTHER`. | warning |
| `DDDLENS-129` | The name of a module suggests another layer than its types. | info |
| `DDDLENS-130` | The layer of a module cannot be told; its dependencies are not checked. | info |

Inwards means: adapters and configuration to the application, the application to the domain; an inbound adapter
may also depend on the configuration, as an entry point that starts the wiring. Dependencies on the
same level are fine, except between adapters. `mavenModules.severity` sets the level of 126–128, strict mode raises
them to errors. Modules with mixed or undetermined layer and modules not analysed are not checked.
`mavenModules.domainAllowed` lifts single libraries for the domain module, e.g. annotations of a serialisation
library.

## Outputs

- **Diagram** `modules/modules.<format>` (`legacy-de`: `module/module`): one frame per layer from left to right
  (inbound adapters, application, domain, outbound adapters, configuration, mixed, undetermined, not analysed), one
  box per module with the groups of its libraries, one arrow per dependency; arrows against the direction are dashed
  and carry the number of their finding. `mavenModules.diagram: false` switches it off.
- **Report**: section *Modules* with layer, types by layer, library groups and dependencies per module, the
  possible parts and, for modules cut by subject, the cut.
- **Export**: section `modules`, see [model-export.md](model-export.md).
- **Architecture page**: section *Modules* (anchor `modules`) with the diagram, the layer and its origin (roles or
  configuration), the number of types with a role and the dependencies, and the findings on the direction.
- **Analysis**: the module of a type is a sign for its role, see [analysis.md](analysis.md).

## Configuration

```yaml
mavenModules:
  diagram: true                 # default true
  check: true                   # default true; checks the direction
  severity: warning             # info | warning | error, for 126–128
  layers:                       # layer per module, before the computed one
    order-boot: configuration   # domain | application | inbound | outbound | configuration
  libraryGroups:                # further prefixes and their group
    com.example.messaging: messaging
  domainAllowed:                # libraries the domain module may use
    - com.fasterxml.jackson.core:jackson-annotations
```

The key `modules` stays what it was: the abbreviations of the modules in the diagrams.
