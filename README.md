# dddlens

**Your microservices through a DDD lens: zoom out to the whole system, zoom in to the aggregate.**

Generated diagrams on every level: domain, processes and operations, read from Git.

English · [Deutsch](README.de.md)

**[See it on real projects](https://frankkimm.github.io/dddlens-showcase/)**: public DDD and hexagonal repositories,
each with documentation, architecture, report, analysis, export and system view.

dddlens generates the diagrams that make the domain-driven architecture of a Java microservice system visible,
straight from the code. Domain-driven design (DDD) builds software around the business domain: a shared language with
the experts, bounded contexts that each own one model, and aggregates that guard its rules
([DDD by Eric Evans](https://www.domainlanguage.com/ddd/)). Your code does not have to be textbook DDD: dddlens reads
layered, hexagonal and ports-and-adapters applications, with or without DDD annotations, from a plain Spring service
to a modular monolith. Roles come from conventions and packages; marker interfaces and annotations only sharpen them.
Zoomed out, it shows how all services work together: bounded contexts and their relations, the
interfaces and events between them. Zoomed in, it shows each service in DDD terms: aggregates, use cases, ports and
adapters, down to the line of code. On every level it adds two more views: the process view, with each BPMN step bound
to the code that runs it, and the operations view, with how each service runs in each environment. dddlens reads all
of it from Git, needs neither a build nor a running system, and keeps its own state in Git as well. The diagrams come
as SVG, PlantUML and nomnoml, deterministic and fit for version control: they stay current with every commit, and
nobody draws them by hand.

dddlens draws all diagrams from its own diagram model;
[DomainLifeCycles](https://www.domainlifecycles.io) reads the call order of command processing
for the sequence diagrams ([rendering](docs/rendering.md#one-model-two-text-forms)).
Your production code and your build artifacts stay untouched: roles from the YAML configuration are woven into
*copies* of your classes, used only for rendering.

> **Status:** early development (0.x). The API and the configuration format may still change.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/dddlens-overview-slim-dark.svg">
  <img src="docs/images/dddlens-overview-slim.svg" width="640" alt="dddlens reads code, BPMN processes, contracts, operations and configuration from Git, builds one model of roles, architecture and system, and shows diagrams, the web UI, a report with findings, a diff and an export; its state lives in Git; it runs as a Maven plugin, on the command line, as a web UI and in a container">
</picture>

## Start in one line

```bash
java -jar dddlens-<version>.jar ui
```

One small jar (4.3 MB) from Maven Central; it loads the rest of its version on demand through
Maven, with the mirrors and proxy of your `settings.xml`. For networks without Maven access the GitHub release has the
offline archive `dddlens-<version>-full.zip`. Details in the [Quickstart](#quickstart).

All features as tiles, with the overview in English and German: [frankkimm.github.io/dddlens](https://frankkimm.github.io/dddlens/); the architecture of dddlens drawn by itself: [frankkimm.github.io/dddlens/architecture](https://frankkimm.github.io/dddlens/architecture/).

<!-- overview:start, written by scripts/Overview.java from docs/site/overview.tsv -->
## Features

| Area | What dddlens does |
|---|---|
| **Roles from several sources** | DomainLifeCycles marker interfaces, jMolecules annotations, single assignments and pattern rules in YAML, optional heuristics. A fixed precedence, code wins. Every role knows its source; contradictions are reported, `strict` turns them into errors. |
| **Domain diagrams** | Overview, one diagram per aggregate and per topic, areas with the way from the command through use case, service and port to the root. |
| **Adapter diagrams** | Inbound with API, services, API models and mappers; outbound with ports, repositories, entities, tables and foreign keys, also from Liquibase changelogs. |
| **Sequence diagrams** | Calls of a use case down to the adapters, from the call order in the bytecode: the writing use cases by default, the reading ones as well with `diagrams.allUseCases: true`. |
| **System overview** | Component diagram and context map with the kind of each relationship, across applications. Interfaces are found in the code: Spring MVC, Jakarta REST, Feign, `RestTemplate`, `WebClient`, JMS, Kafka, RabbitMQ, SmallRye Reactive Messaging, JPA, Spring Data, Panache, MyBatis, Spring JDBC, Javalin. OpenAPI descriptions become contracts of the system: who provides them and who uses them, also declared with `consumesApis`, with coverage and deviations as findings. Systems from the catalogue colour the outline of each box, with a legend. REST clients are connected outside outbound adapters too. |
| **Frontends** | Angular frontends in TypeScript, read from their sources: routes, also lazy ones, components, templates, services, HTTP calls, NgRx actions and effects. Every call is matched through an operation of an OpenAPI description to the endpoint of a Java application; unused operations, calls without an endpoint and calls that cannot be resolved become findings. The frontend shows up in the system overview with the connections its code proves, with diagrams per frontend and route. |
| **Operations** | How the applications are delivered: Argo CD definitions and Helm charts with their values per environment, read from Git and rendered locally, every resource assigned to an application. Tree of resources with icons, configuration values per environment with a link to every place a value comes from, secrets by name and key only, reachability from outside, network and mesh rules at the connections, environment matrix, comparison of two environments, Backstage catalogue. Works offline from local copies of the repositories. See [docs/operations.md](docs/operations.md). |
| **Events and AsyncAPI** | Message channels with their target, also named by a configuration key with its values per profile; distribution and subscription at the broker; SmallRye Reactive Messaging. AsyncAPI descriptions are the contract: channels of the code are assigned to contract channels, applications and external systems connected over them, deviations become findings. Handovers over tables (an outbox) lead from the channel back to the use case that triggers it. See [docs/events.md](docs/events.md). |
| **BPMN processes** | Reads the BPMN 2.0 models of an application and of further repositories, binds every step to the code that performs it (Camunda 8: job workers by annotation, registration or configuration patterns), follows the chain into use cases, ports and adapters, connects messages with channels, and draws the models as modelled and a process map across applications. In the web UI every step leads to its worker, use case and code. See [docs/processes.md](docs/processes.md). |
| **Distribution** | One small jar, `dddlens-<version>.jar`, with the subcommands `ui`, `run`, `diff`, `analyze`, `config`, `install` and `clean`. It loads the rest of its version on demand through Maven, with the mirrors, proxy and credentials of `settings.xml`, so a network that reaches only a Maven repository is enough. For networks without Maven access the GitHub release carries the offline archive `dddlens-<version>-full.zip`; the container image carries the command line as well. |
| **Container and Kubernetes** | The web UI as a container image that carries the command line as well (`dddlens` on the path), built with one Maven profile, also on a base image of your own, and complete offline with its extensions; a Helm chart runs it as one pod with a volume and the workspace from a ConfigMap. On a computer everything lives in one central folder, `~/.dddlens` or `DDDLENS_HOME`; `dddlens install` sets up the start scripts. See [docs/kubernetes.md](docs/kubernetes.md). |
| **Parts and bounded contexts** | Every type assigned to a part, the relationships between parts derived from the code, shared kernels and foreign concepts marked, a domain diagram per part. |
| **Report and findings** | `report.md` / `report.html` with role and source of every type; types without a role and contradictions as findings; the build can fail on errors. |
| **Architecture diff** | Compares two states (model exports or git states): types, roles, relations, ports, interfaces, tables, findings. Markdown for the pull request and JSON; `--fail-on` for CI. |
| **Proposed configuration** | `analyze` proposes a first `dddlens.yaml` from the classes or the sources; an existing one stays unchanged. It also proposes the frontends of a workspace, from `package.json`, the proxy configuration and the generator scripts. |
| **Conventions instead of entries** | Ten conventions cover what most applications share: rules of the architecture profile, technical packages, nested types, a package per part, parts derived from use and from the main subject, data access of ports and read models, adapter groups, aggregate flows, diagram defaults, handovers over tables. Each can be switched off. `dddlens config --effective` and the web UI show the effective configuration with the origin of every entry; `analyze` and fixes write only what deviates. |
| **Without a build, from outside** | Reads Java sources and compiles them itself, also from a git repository at a fixed commit. A workspace documents several applications in one run without touching them. Jakarta REST classes are found outside the adapter packages too, also when only a generated interface declares the path. |
| **Web UI** | From the system through part, use case and type down to the code. Fix findings, maintain rules with a preview, record full runs as a commit, history of the key figures, compare two states, wizard for new workspaces. Views of frontends, routes and operations; a use case with lines between the boxes and every call down to its line of code; processes with their modelled diagram; deployments with their tree of resources and the environment matrix. A search over the whole workspace. See [docs/ui.md](docs/ui.md). |
| **Git is the memory** | No database: dddlens keeps its state in Git. The web UI records full runs as local commits and never pushes; from the commits come the history of the key figures, the open changes of a configuration and the comparison of two git states. `diff` compares two states for the pull request, and a workspace can fix each project at a commit. See [docs/ui.md](docs/ui.md#full-runs-and-recording). |
| **Formats and export** | SVG images by default, next to PlantUML, nomnoml and HTML, rendered by dddlens itself without Graphviz or Node.js, deterministic and fit for version control; BPMN models drawn as modelled. Labels in English or German. `model.json` for your own tools. |
| **Extensions** | Languages, technologies and output formats are extensions behind a SPI: Spring, JAX-RS, MicroProfile, Feign, JMS, Kafka, RabbitMQ, JPA, Quarkus, MyBatis, MapStruct, Javalin, SmallRye Reactive Messaging and more for Java, TypeScript with Angular and NgRx, OpenAPI and AsyncAPI, BPMN with Camunda 8, Argo CD and Helm. An extension of your own is a jar with an entry in `META-INF/services`, loaded by the workspace, the command line or the Maven plugin; built-in ones can be switched off. |

### Good for

- **Getting to know a code base:** Aggregates, use cases, ports and adapters at a glance, down to the code instead of searching through packages.
- **Living architecture documentation:** Diagrams come from the code on every build and do not go stale. Deterministic images can be checked in and sit next to handwritten documentation.
- **Reviewing pull requests:** The architecture diff shows what changes in roles, ports and interfaces; CI can, for example, reject new types without a role.
- **Introducing or sharpening domain-driven design:** The report shows which types have no role yet and where code and configuration contradict each other.
- **A landscape of several services:** Who calls whom over which interface, which channels and databases they share, how the bounded contexts relate.
- **From the process to the pod:** Which step of a business process runs in which code, in which application and in which environment, with the configuration values that apply there.
- **Taking stock of a foreign project:** Document a public or inherited repository without a build of your own, starting from a proposed configuration.

### Scope and limits

- **Language and build:** Java with Maven; frontends in TypeScript with Angular; processes in BPMN 2.0 for Camunda 8; deployments with Argo CD and Helm. dddlens runs on JDK 25; the analysed classes may target older Java versions.
- **Static analysis:** Classes, sources, configuration, BPMN models and deployment definitions, no runtime behaviour; Helm charts are rendered locally, no cluster is asked. From sources without a build dddlens sees less than from built classes.
- **Non-invasive:** Roles from the configuration are woven only into copies of the classes; the application and its artifacts stay untouched.
- **Maturity:** Version 0.x, configuration format and API may still change. Apache License 2.0.
<!-- overview:end -->

## The whole picture

Everything dddlens reads, builds, writes and shows, with the ways to run and to get it:

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/dddlens-overview-dark.svg">
  <img src="docs/images/dddlens-overview.svg" alt="dddlens reads code, frontends, the roles declared in it and its configuration, contracts and the catalogue, BPMN processes and deployments, builds one role and architecture model with systems and contracts, keeps its state in Git and writes diagrams, reports and a model export; one small jar runs the web UI and the command line, also as a container in Kubernetes, next to the Maven plugin">
</picture>

## Quickstart

Requirements: **JDK 25** to run the plugin (the analysed classes may target older Java versions), Maven 3.9.

1. dddlens is on Maven Central under the group `de.kimmlingen.dddlens`; nothing to install. The start artifact
   `dddlens-<version>.jar` (web UI and command line in one small jar, it loads the rest through Maven) and the offline
   archive `dddlens-<version>-full.zip` (everything inside, for networks without Maven access) are attached to every
   [release](https://github.com/frankkimm/dddlens/releases); the start artifact lies on Maven Central as well:

   ```bash
   mvn dependency:copy -Dartifact=de.kimmlingen.dddlens:dddlens:0.4.0 -DoutputDirectory=.
   java -jar dddlens-0.4.0.jar install    # optional: the command dddlens in ~/.dddlens/bin
   ```

   To build it yourself instead: `mvn install -DskipTests` in a clone of this repository; the start artifact is then
   `dddlens-launcher/target/dddlens-0.4.0.jar`.

2. Add the plugin to the module whose classes you want to see (or to a separate module that depends on them):

   ```xml
   <plugin>
       <groupId>de.kimmlingen.dddlens</groupId>
       <artifactId>dddlens-maven-plugin</artifactId>
       <version>0.4.0</version>
       <executions>
           <execution>
               <goals>
                   <goal>diagram</goal>
               </goals>
               <!-- Only in a separate module: analyse the classes of these dependencies -->
               <configuration>
                   <artifacts>
                       <artifact>com.example:shop-domain</artifact>
                       <artifact>com.example:shop-application</artifact>
                   </artifacts>
               </configuration>
           </execution>
       </executions>
   </plugin>
   ```

3. Describe the roles your code does not declare itself in `dddlens.yaml` next to the `pom.xml`:

   ```yaml
   version: 1
   basePackage: com.example.shop
   scope:
     packages: [domain.., application..]
   rules:
     - { package: domain, kind: record, nameSuffix: Id, role: IDENTITY, priority: 10 }
     - { package: domain, kind: record, role: VALUE_OBJECT }
     - { package: application.port.in, nameSuffix: UseCase, role: [APPLICATION_SERVICE, PRIMARY_PORT] }
     - { package: application.port.in, nameSuffix: Command, role: DOMAIN_COMMAND }
     - { package: application.port.out, kind: interface, role: SECONDARY_PORT }
   classes:
     - { class: domain.Order, role: AGGREGATE_ROOT }
     - { class: application.port.out.OrderRepository, role: REPOSITORY, aggregate: domain.Order }
   ```

4. Run `mvn verify` and open `target/dddlens/index.html`. `target/dddlens/report.md` lists every type with its role
   and its source; types in scope without a role are reported there.

The complete configuration is described in [docs/configuration.md](docs/configuration.md); the example
applications in [dddlens-examples](dddlens-examples) show all features.

## Web UI

The web UI shows a workspace in the browser: from the system down to a part, a use case, a type and its code. It
corrects findings and maintains rules and parts with a preview, runs and records full runs as a commit, shows the
history of the key figures and compares two states in the views, and builds a workspace with a wizard. One process
serves both the interface and the user interface; by default it listens on `127.0.0.1` only.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/screenshots/use-case-dark.png">
  <img src="docs/images/screenshots/use-case.png" width="720" alt="The web UI: a use case of the cargo example dddsample from its callers through application and domain to its repositories">
</picture>

More views (system, process, operations, aggregate) on the [start page](https://frankkimm.github.io/dddlens/).

1. Take the start artifact `dddlens-<version>.jar` from a [release](https://github.com/frankkimm/dddlens/releases) or
   from Maven Central (see [Quickstart](#quickstart)). To build it yourself: `mvn -Pui clean install -DskipTests` (the
   profile `ui` downloads Node itself), the jar is then `dddlens-launcher/target/dddlens-0.4.0.jar`.

2. Start it with JDK 25 in the folder with the workspace file (see
   [Documentation from outside](#documentation-from-outside)):

   ```bash
   java -jar dddlens-0.4.0.jar ui dddlens-workspace.yaml
   ```

   The first start loads the web UI through Maven (your `settings.xml` with its mirrors and proxy) and remembers its
   class path; later starts need no network. The browser opens `http://127.0.0.1:8686/`. Options: `--run` analyses
   all applications first (`--run=a,b` only these), `--port 9000`, `--no-browser`. Without a workspace file the
   start page lets you open one or create one with the wizard.

To try it without a project of your own: start it with `--run` on
[dddlens-examples/ui-workspace/dddlens-workspace.yaml](dddlens-examples/ui-workspace/dddlens-workspace.yaml).
The views, options and the interface are described in [docs/ui.md](docs/ui.md).
To run it in a cluster, see [docs/kubernetes.md](docs/kubernetes.md).

## Documentation from outside

dddlens can also document applications without touching them: a workspace file names their Maven artifacts, the
configuration and, optionally, the build command. One run documents all of them and writes an entry page.

```yaml
# dddlens-workspace.yaml
version: 1
applications:
  - name: shop
    version: 1.0.0
    analysis: [com.example:shop-domain, com.example:shop-application]
    classpath: [com.example:shop-adapter-in-rest, com.example:shop-adapter-out-jpa]
    config: ../shop/dddlens.yaml
    build: { directory: ../shop, command: mvn clean install -DskipTests }
```

```bash
dddlens run                                                   # command line (java -jar dddlens-<version>.jar run)
mvn de.kimmlingen.dddlens:dddlens-maven-plugin:0.4.0:workspace   # the same without a project
```

Every application gets its outputs in `<name>/`, the entry page is `index.html` next to the workspace file. A
failing application does not stop the others; the exit code tells whether all succeeded. Format, options and exit
codes: [docs/workspace.md](docs/workspace.md). dddlens documents itself this way as well
([src/dddlens/dddlens-workspace.yaml](src/dddlens/dddlens-workspace.yaml)).

### System overview

A run of all applications also draws the system they form, in `system/` next to the workspace file: a component
diagram with every offered interface and every client, the message channels and the databases, and a context map of
the bounded contexts with the kind of each relationship (Conformist, Anticorruption Layer, …). dddlens finds the
interfaces in the code: HTTP endpoints of Spring MVC controllers and Jakarta REST resources (web user interfaces
marked), Feign clients and calls of `RestTemplate`, `WebClient` and the Jakarta REST client, JMS, Kafka and RabbitMQ
channels, and the database access (JPA, Spring Data, Panache, MyBatis). It connects a client with the endpoints of
another application that have the same HTTP method and path, and senders with receivers of the same named channel
([docs/workspace.md](docs/workspace.md#interfaces-found-in-the-code)). External systems such as a front end, a partner
system or a shared database, and corrections, are declared in the workspace file:

```yaml
externalSystems:
  - { name: shop-frontend, kind: frontend }
  - { name: bank, kind: partner }
relations:
  - { from: shop-frontend, to: order-service, interface: OrdersApi }
  - { from: payment-service, client: BankRestClient, to: bank, kind: conformist }
```

Kinds without declaration are suggested from the code and marked as suggestion; clients without target are findings
in the report. Example: [dddlens-examples/system](dddlens-examples/system/dddlens-workspace.yaml); details in
[docs/workspace.md](docs/workspace.md#system-overview).

## Parts of an application

Larger applications declare their areas, subdomains or bounded contexts in `dddlens.yaml`. dddlens assigns every type
to a part, derives the relationships between the parts from the code, draws a domain diagram per part and shows the
part in front of class names. Declared bounded contexts appear as boxes inside their application in the context map,
together with the concepts of other systems the application uses and planned systems:

```yaml
partitionKind: bounded-context
partitions:
  - { name: Ordering, aggregates: [domain.Order] }
  - { name: Billing, aggregates: [domain.Invoice] }
  - { name: Shared, kind: shared-kernel, packages: [domain.common..] }
foreignConcepts:
  - { owner: payment, types: [domain.PaymentId] }
```

Example: [dddlens-examples/shop-contexts](dddlens-examples/shop-contexts); details in
[docs/bounded-contexts.md](docs/bounded-contexts.md).

## Architecture diff

`dddlens diff` compares two states of the architecture and writes a report for a pull request
(`architecture-diff.md`) and a machine-readable result (`architecture-diff.json`): added, removed and moved types,
changed roles and their sources, relations, ports, adapters, interfaces with operations, tables, findings and, for a
workspace, the connections between applications.

```bash
dddlens diff before/target/dddlens after/target/dddlens --stdout          # two model exports
dddlens diff --workspace dddlens-workspace.yaml --from origin/main         # two git states of a workspace
dddlens diff --workspace dddlens-workspace.yaml --from main --fail-on new-unassigned,new-errors
```

The command ends with `0` also when there are changes; conditions named with `--fail-on` lead to `1`, invalid input
to `2`. Details in [docs/diff.md](docs/diff.md).

A first configuration is proposed from the classes:

```text
dddlens analyze dddlens-workspace.yaml                                     # all applications of a workspace
mvn de.kimmlingen.dddlens:dddlens-maven-plugin:analyze                      # one project
```

An existing configuration stays unchanged; the proposal then goes next to the report. Details in
[docs/analysis.md](docs/analysis.md).

## Without a build

dddlens also reads the Java sources of a project and compiles them itself, so a project need not be built. Name the
project directory, or a git repository at a fixed commit that dddlens fetches, in the workspace file:

```yaml
version: 1
applications:
  - name: petclinic
    repository:
      url: https://github.com/spring-projects/spring-petclinic
      commit: 500158f732419217507c7656904b8e6aa1bcc0d6
```

```text
dddlens analyze dddlens-workspace.yaml     # proposes petclinic/dddlens.yaml from the sources
dddlens run dddlens-workspace.yaml         # documents it with the proposal
```

`source` chooses classes or sources (default `auto`: classes if the project is built). Details, including what the
sources cannot show, in [docs/sources.md](docs/sources.md); public examples documented this way in the
[gallery](https://frankkimm.github.io/dddlens-showcase/).



## Plugin parameters

Goal `dddlens:diagram`, default phase `verify`. The goal `dddlens:workspace` is described in
[docs/workspace.md](docs/workspace.md).

| Parameter | Property | Default | Meaning |
|---|---|---|---|
| `configFile` | `dddlens.config` | `${project.basedir}/dddlens.yaml` | configuration |
| `classesDirectories` | – | `${project.build.outputDirectory}` | class directories to analyse |
| `artifacts` | – | none | dependencies (`groupId:artifactId`) to analyse as well |
| `outputDirectory` | `dddlens.outputDirectory` | `${project.build.directory}/dddlens` | output |
| `strict` | `dddlens.strict` | `false` | warnings of strict-capable categories become errors |
| `failOnError` | `dddlens.failOnError` | `true` | fail the build on error findings |
| `skip` | `dddlens.skip` | `false` | skip the goal |
| `disabledPlugins` | – | none | identifiers of extensions to switch off, e.g. `java-kafka` |

All other dependencies of the module form the class path of the analysis, e.g. adapter modules for the adapter
diagrams. The `<dependencies>` of the plugin itself are further extensions, e.g. the recognition of a company
library: [docs/extensions.md](docs/extensions.md).

## Where roles come from

| Source | Example | Precedence |
|---|---|---|
| DomainLifeCycles marker interfaces | `class Order implements AggregateRoot<OrderId>` | 1 (highest) |
| jMolecules annotations and interfaces | `@AggregateRoot`, `@SecondaryPort` | 2 |
| YAML single assignments (`classes`) | `{ class: domain.Order, role: AGGREGATE_ROOT }` | 3 |
| YAML pattern rules (`rules`) | by package, kind, name suffix, supertype; ordered by `priority` | 4 |
| Heuristics, only when switched on | `heuristics.inheritRoleToSubtypes` | 5 |

Code wins over configuration. If they contradict each other, the report shows a warning and the overruled
assignment; `strict` turns it into an error. Every role in the model knows its source.

## Outputs

| Output | Content |
|---|---|
| `domain/overview`, `domain/aggregate-<Name>`, `domain/topic-<Name>` | domain diagrams: aggregates and frames around their roots |
| `domain/area-<Root>` without aggregates | one area of the domain picture: the frame of the root and the way from the commands through the use cases, services and ports to it; only areas a command and its use case lead to |
| `domain/<overviewName>` without aggregates | domain picture: the domain in frames around its roots, application models in frames of their own, read models, use cases, services and ports around them |
| `adapter-in/…` | inbound adapters with API, services, API models and mappers |
| `adapter-out/…` | outbound adapters with ports, repositories, entities, tables and foreign keys |
| `sequences/sequence-<Service>.puml` | calls of a writing use case down to the adapters; with `allUseCases` of every use case ([rule](docs/configuration.md#sequence-diagrams)) |
| `report.md` | role and source of every type, findings; with the format `html` also as `report.html` |
| `model.json` | the same model for tools: types, roles with their sources, relations, findings, and the adapters with the interfaces they offer and use ([format](docs/model-export.md)) |
| `index.html` | all diagrams in the browser; with the format `svg` as images with a switch between PlantUML and nomnoml |
| `*.plantuml.svg`, `*.svg`, `diagrams.md` | with the format `svg`: images rendered from PlantUML and from nomnoml, and a page with one image per diagram ([rendering](docs/rendering.md)) |
| `processes/<key>.bpmn.svg` | with the format `svg`: each BPMN model as its modeller drew it; a workspace run adds the diagram `system-process-map` to the system overview ([processes](docs/processes.md)) |
| `deployment-<environment>-<application>` | with `deployments` in the workspace file: the tree of resources per application and environment, and the section „Operations“ of the system pages ([operations](docs/operations.md#outputs)) |

Every diagram is written as nomnoml, PlantUML, HTML and, by default, as SVG image (name `output.formats` without
`svg` for none); dddlens renders the images itself, without Graphviz, Node.js or a script. The output is
deterministic, the images are the same on every operating system. Labels exist in English and
German (`output.language`). A workspace run adds `build.log` per application (if it builds) and the entry page
`index.html` next to the workspace file.

### Display options

Every class carries a short abbreviation of its layer and module in front of its name, e.g.
`⟦in:aiw⟧ PlaceOrderUseCase` (inbound port in module `…-adapter-in-web`), and every diagram a small footer with the
versions of the application and of dddlens; the legend explains the abbreviations. Legend, fields, methods, layout,
abbreviations and footer can be set for all diagrams, per kind and per diagram:

```yaml
display:
  versions: none                # e.g. for diagrams under version control
  adapters: { methods: false }
  diagrams:
    aggregate-Order: { legend: false, layout: AGGREGATES_LEFT }
```

With `display: { origin: none, versions: none }` the diagrams are those of earlier versions. Details:
[configuration](docs/configuration.md#display-options).

## Modules

| Module | Content |
|---|---|
| `dddlens-domain` | role model, architecture model, adapter model, workspace; no framework |
| `dddlens-application` | use cases, services and ports |
| `dddlens-spi` | extension points for languages, technologies, role sources, exports and page formats, see [docs/extensions.md](docs/extensions.md) |
| `dddlens-java` | the language Java as extension: classes and sources, adapters, sequences (DomainLifeCycles), foreign keys (Liquibase); every technology a package and an extension of its own (Spring, JAX-RS, JPA, Kafka, …) |
| `dddlens-output` | output formats as extensions: JSON exports, page formats Markdown, AsciiDoc, HTML |
| `dddlens-api` | descriptions of interfaces as extensions: OpenAPI specifications with their operations; the software catalogue (Backstage) |
| `dddlens-typescript`, `dddlens-typescript-runtime` | the language TypeScript as extension: reads the sources of a frontend with the TypeScript compiler in GraalJS, with Angular and NgRx as its technologies; the runtime module carries only the compiler, see [docs/frontends.md](docs/frontends.md) |
| `dddlens-process` | business process models as extensions: a reader of BPMN 2.0 files and the dialect of the Zeebe engine, see [docs/processes.md](docs/processes.md) |
| `dddlens-deployment` | deliveries as extensions: definitions of GitOps tools, Helm charts rendered with helm-java and the resources of Kubernetes, OpenShift and Istio they create; loaded on demand, see [docs/operations.md](docs/operations.md) |
| `dddlens-adapter-out-*` | `plugins` (loading the extensions), `yaml` (configuration, workspace file), `render` (diagram model with PlantUML and nomnoml, diagrams, reports, pages), `profiles` (architecture profiles of the analysis), `maven` (artifact resolution, projects without build), `process` (build commands, the central folder with its caches and start scripts, the settings of the computer, removing leftovers of aborted runs, dialogs of the system, starting the IDE), `git` (states of a repository for the diff, read only; fetching repositories) |
| `dddlens-renderer-plantuml`, `dddlens-renderer-nomnoml`, `dddlens-renderer-bpmn` | renderers of images (PlantUML, nomnoml, BPMN models), loaded through Maven on demand whenever images are written, which is the default |
| `dddlens-bootstrap` | composition root |
| `dddlens-maven-plugin` | goals `diagram`, `workspace` and `analyze` |
| `dddlens-launcher` | the start artifact `dddlens-<version>.jar`: starts the web UI (`ui`) or the command line, loads them through Maven on the first start and remembers their class path |
| `dddlens-cli` | command lines `dddlens run`, `diff`, `analyze`, `clean`, `config` and `install` |
| `dddlens-ui` | web UI: server and user interface in one jar, started by the start artifact, see [docs/ui.md](docs/ui.md) |
| `dddlens-image` | offline archive `dddlens-<version>-full.zip` and container image (web UI, command line on the PATH); every build fills their Maven repository with dddlens and what it loads on demand and checks it offline, see [docs/kubernetes.md](docs/kubernetes.md) |
| `dddlens-process-worker` | optional workers for a Zeebe engine of one's own: each step of the process that brings the architecture documentation up to date calls the web UI server over REST; not part of the command line or the web UI |
| `dddlens-examples`, `dddlens-acceptance-tests`, `dddlens-maven-plugin-it`, `dddlens-test-support` | example applications (with an example extension), acceptance tests, Invoker tests of the plugin and test helpers, not published |

## dddlens drawn by dddlens

dddlens describes its own architecture in [src/dddlens/dddlens.yaml](src/dddlens/dddlens.yaml). Every build checks
it without images: every type lies in one area and the areas use each other only in the known places
(`SelfPartitionsAcceptanceTest`), and the overview image has no box across a frame
(`SelfOverviewImageAcceptanceTest`).

All diagrams with their images, the architecture page and the report are published with every release on the
GitHub Pages, [frankkimm.github.io/dddlens/architecture](https://frankkimm.github.io/dddlens/architecture/), for
example:

- the domain picture: the role model of dddlens in frames around its roots, with the use cases, services and ports
  that work on it ([domain/overview](https://frankkimm.github.io/dddlens/architecture/domain/overview.plantuml.svg));
- the outbound adapters and the ports they implement
  ([adapter-out/adapter-out-overview](https://frankkimm.github.io/dddlens/architecture/adapter-out/adapter-out-overview.plantuml.svg));
- the sequence of the use case that builds the architecture model, from the call order in the bytecode
  ([sequences/sequence-BuildArchitectureModel](https://frankkimm.github.io/dddlens/architecture/sequences/sequence-BuildArchitectureModel.plantuml.svg)).

To make them locally: `dddlens run src/dddlens/dddlens-workspace.yaml` (command line) writes them to
`src/dddlens/target/self`.

## Documentation

- Configuration: [docs/configuration.md](docs/configuration.md)
- Images and diagram page: [docs/rendering.md](docs/rendering.md)
- Workspace files, command line and goal `workspace`: [docs/workspace.md](docs/workspace.md)
- Parts of an application and bounded contexts: [docs/bounded-contexts.md](docs/bounded-contexts.md)
- Use case views, everything a use case touches, also across applications: [docs/use-case-views.md](docs/use-case-views.md)
- Documentation pages next to handwritten documentation: [docs/documentation-pages.md](docs/documentation-pages.md)
- Architecture diff: [docs/diff.md](docs/diff.md)
- Analysis, proposal of the configuration: [docs/analysis.md](docs/analysis.md)
- Without a build: sources, project directories and fetched repositories: [docs/sources.md](docs/sources.md)
- Model export: [docs/model-export.md](docs/model-export.md)
- Web UI: [docs/ui.md](docs/ui.md)
- Frontends (TypeScript, Angular): [docs/frontends.md](docs/frontends.md)
- Events and AsyncAPI: [docs/events.md](docs/events.md)
- Business processes (BPMN): [docs/processes.md](docs/processes.md)
- Operations view: deliveries, environments and catalogue: [docs/operations.md](docs/operations.md)
- Running dddlens in Kubernetes: [docs/kubernetes.md](docs/kubernetes.md)
- Maven modules as architecture facts: [docs/modules.md](docs/modules.md)
- Extensions: [docs/extensions.md](docs/extensions.md)
- Contributing: [CONTRIBUTING.md](CONTRIBUTING.md)

## License

Apache License 2.0 – see [LICENSE](LICENSE).

The command line and the goal `workspace` use [MIMA](https://github.com/maveniverse/mima) (Eclipse Public License
2.0) with the Maven Resolver (Apache License 2.0) to resolve artifacts, and [picocli](https://picocli.info) (Apache
License 2.0) for the command line. Sources are compiled with the Eclipse Compiler for Java
([ECJ](https://github.com/eclipse-jdt/eclipse.jdt.core), Eclipse Public License 2.0). They are used unchanged as
libraries. [NOTICE](NOTICE) names where each delivery lists its libraries: the start artifact in
`META-INF/dddlens-THIRD-PARTY.txt`, the modules it loads in `META-INF/<artifact>-THIRD-PARTY.txt`, the offline archive
in `THIRD-PARTY.txt` at its top.

## Acknowledgements

dddlens owes its idea to [DomainLifeCycles](https://www.domainlifecycles.io): drawing diagrams
straight from the code of a domain-driven application. It still reads the call order of command processing with it.
dddlens is built on [SootUp](https://soot-oss.github.io/SootUp/) (bytecode analysis), [PlantUML](https://plantuml.com)
and [nomnoml](https://nomnoml.com) (text diagrams), [bpmn-js](https://bpmn.io/toolkit/bpmn-js/) (BPMN),
[jMolecules](https://github.com/xmolecules/jmolecules) (DDD annotations),
[helm-java](https://github.com/manusa/helm-java) (Helm), [MIMA](https://github.com/maveniverse/mima) (Maven
resolution) and [Angular](https://angular.dev) (web UI). Their licences are listed in [NOTICE](NOTICE).
