# Changelog

All notable changes to dddlens. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), the
versions [Semantic Versioning](https://semver.org/); as long as the version is 0.x, configuration format and API may
still change.

Changes are collected under the next version, marked _unreleased_; the release puts its date there. The release
workflow takes the section of the tagged version as the text of the GitHub release.

## [0.2.0] – 2026-12-11

### Added

- **Code figures.** While reading the sources of the analysed modules, dddlens counts source files, lines of code
  (without blank lines) and the five largest classes by lines; tests and generated code in the build folder are left
  out. The figures belong to the application model and appear in the report, on the architecture page, in the model
  export (`application.code`) and in the web UI (system overview card, application header, largest classes linking
  to the code). Applications read only from archives have no figures.
- **Frontends.** A workspace can name the frontends that call its applications (`frontends:` in
  `dddlens-workspace.yaml`). dddlens reads their TypeScript sources without building or running them and follows each
  route through components, templates and services to the HTTP calls; Angular (routes including lazy ones,
  components, templates, injection, `HttpClient`, `EventSource`), NgRx Store (actions, effects), NgRx SignalStore,
  generated clients and HTTP wrappers of your own. Each call is matched through an operation of an OpenAPI
  description (from a file, a jar with `META-INF/openapi.yaml` or a URL) to the endpoint of an analysed application.
  New findings: unused operation, call without endpoint, call that cannot be resolved, call not reachable from a
  route, ambiguous call. The system overview shows the frontend as an application with the connections its code
  proves; the report lists routes and findings; diagrams per frontend and route. See [docs/frontends.md](docs/frontends.md).
- **Proposed frontends.** The wizard of the web UI and `analyze` propose the frontends of a workspace from
  `package.json`, the proxy configuration, the generator scripts and the HTTP ports of the backends.
- **Javalin.** Routes of Javalin applications are read from the bytecode.
- **Spring JDBC.** Access through `JdbcTemplate`, `NamedParameterJdbcTemplate` and subclasses of `JdbcDaoSupport`
  counts as database access.
- **Conventions instead of entries.** Ten conventions apply without an entry in `dddlens.yaml` and can be switched
  off one by one under `conventions:`: `profileRules`, `technicalPackages`, `nestedTypes`, `partitionPackages`,
  `partitionDerivation` (now also by the main subject: what a type returns, then its name after a leading verb),
  `aggregateFlows`, `adapterGroups`, `dataAccess` (ports and read models get their links to the aggregates from
  their adapters and fields), `diagramDefaults` and `handovers` (handovers over tables). See
  [docs/configuration.md](docs/configuration.md#conventions).
- **Effective configuration.** `dddlens config --effective` prints the configuration of a run with the origin of each
  entry (file, convention, profile) as YAML or JSON; the report has a section _Conventions_; the web UI shows the
  same in the tab _Effective_ and removes entries a convention covers. `analyze` and _Fix …_ write only what deviates
  from the conventions.
- **Extensions behind a SPI.** Languages, technologies, descriptions of interfaces and output formats are extensions
  (`dddlens-spi`): built in are Spring, Spring Web, Spring Data, JAX-RS, MicroProfile, Feign, JMS, Kafka, RabbitMQ,
  JPA, Quarkus, MyBatis, MapStruct, Javalin, jMolecules, DomainLifeCycles and further libraries for Java, TypeScript
  with Angular and NgRx, and OpenAPI. An extension of your own is a jar with an entry in `META-INF/services`, loaded
  through `plugins:` in the workspace, `--plugin` on the command line or `<dependencies>` of the Maven plugin; built-in
  ones can be switched off (`plugins.disable`, `--disable-plugin`, `<disabledPlugins>`). `--version`, the model export
  and the report name the extensions. See [docs/extensions.md](docs/extensions.md).
- **Web UI.**
  - Views of a frontend, a route and an operation; frontends appear as callers in the system.
  - A use case shows lines between its boxes (dashed across an interface with several implementations) and a table
    of its calls; _Code_ opens the excerpt at the line of the call.
  - Code of frontends from a repository is shown from the checked-out copy.
- **Model export.** Additive, the format stays 1: the extensions of the run (`generator.extensions`), per use case
  its `edges` and `steps` with the line of each call, `operations` and `frontends` in the export of the system.
- **Gradle projects from sources.** A project directory with a Gradle build instead of a `pom.xml`, Groovy or Kotlin
  DSL, also a project inside a multi-project build, is read from the text of its scripts without running Gradle:
  projects of the settings, group, version and language level, dependencies of `implementation`, `api`,
  `compileOnly` and `compileOnlyApi` including the version catalog, versions from platforms, `constraints` and the BOM
  of the Spring Boot plugin. The wizard proposes Gradle projects with their modules. See
  [docs/sources.md](docs/sources.md#gradle-projects).
- **Events and AsyncAPI.** See [docs/events.md](docs/events.md).
  - _AsyncAPI as contract:_ the extension `api-asyncapi` reads AsyncAPI 3.x and 2.x (YAML or JSON, file, jar or URL,
    bundled or with `$ref`). Applications name their descriptions under `apis:` in the workspace; `analyze` and the
    wizard propose them. Channels of the code are assigned to contract channels by the workspace (`channels:`), by
    their message types or by their address; the system overview connects applications and external systems over
    contract channels, external systems name them under `receives:` and `sends:`. New findings of the system:
    unused contract channel or message, channel without contract, ambiguous channel, message type not in the
    contract, channel without receiver.
  - _Targets from the configuration:_ a target named by `@ConfigProperty`, Spring `@Value` or a placeholder in a
    listener is named after its key; the report gives its values per profile from `application.{properties,yaml,yml}`
    and the profile files, environment variables as such. The same applies to every technology.
  - _Distribution and subscription:_ the target of a channel holds address, distribution per profile (one receiver
    or every subscription, also from a configured routing) and the queue a receiver reads through (`address::queue`).
    Findings for senders and receivers that expect different distributions and for receivers sharing a point-to-point
    address.
  - _Handover paths:_ handovers over tables (an outbox) between use cases are chained into paths to the channels, with
    the use cases that trigger them; convention `handovers`, per table `tables.<name>.handover`. Finding
    `DDDLENS-137` for a path that returns to itself.
  - _SmallRye Reactive Messaging:_ `@Incoming`, `@Outgoing` and emitters with `@Channel` (extension `java-smallrye`),
    addresses and connectors from `mp.messaging.*`.
  - _Outputs:_ section _Channels_ and _Handover paths_ in the report, channel nodes with contract channel and message
    types, a diagram per contract channel, `contractChannels` (each with its `drawing`) and the channels of the
    applications in `system.json`, `handoverPaths` and the `uses` of tables in `model.json`; in the web UI the
    contract channels, a page per contract channel and the channels of an application, with _Assign_ and _Fix …_
    writing into the workspace file, and connections over channels in the drawing of the system. The diagram of a
    contract channel and its drawing in the web UI show the same: the use cases on the paths of handovers with their
    tables, senders and receivers with their adapters, how a sender hands messages on, the queue of each receiver,
    and the address and messages of the channel.
  - Findings `DDDLENS-138` (AsyncAPI version not supported) and `DDDLENS-139` (reference that cannot be followed).

### Changed

- **Version 0.2 of the extension points.** Extensions built for 0.1 must be built again; their sources stay valid,
  the new hooks have defaults ([docs/extensions.md](docs/extensions.md#version-of-the-extension-points)).
- **Conventions are on by default.** An existing `dddlens.yaml` keeps working, but a convention may now decide where
  the file says nothing, e.g. the part of a type or the aggregates a port reads and writes. Switch a convention off
  under `conventions:` to get the previous behaviour; the report and `dddlens config --effective` show what each one
  decided.
- **Modules.** `dddlens-adapter-out-bytecode`, `-sources`, `-dlc` and `-liquibase` are merged into `dddlens-java`,
  `dddlens-adapter-out-json` became `dddlens-output`. New: `dddlens-spi`, `dddlens-adapter-out-plugins`,
  `dddlens-api`, `dddlens-typescript` and `dddlens-typescript-runtime`. This matters only if you depend on these
  modules directly; the Maven plugin, the command line and the web UI are used as before.
- **Endpoints of generated interfaces** get their HTTP method and path from the OpenAPI descriptions of the
  frontends, so that clients of other applications find them in the system overview.
- **Faster web UI.** Rules and parts no longer wait for other applications; translated sources are kept per
  application while the process runs and translated again only when sources, resources, POMs or class path change.

### Fixed

- Sequence diagrams are stable from run to run: the entry methods of a use case, and with them the participants,
  follow the order of the source instead of the order reflection happens to return. Diagrams checked in with 0.1.0
  may change once more, then no longer without a change in the code.
- The executable jar of the web UI (`dddlens-ui-<version>.jar`) on Maven Central and in the GitHub release contains
  the browser application again; 0.1.0 showed only a page saying it was built without it. The release now stops if
  the browser application is missing.
- Images of frontends, routes and parts in the web UI use the configured form (PlantUML by default) also when a
  workspace renders both PlantUML and nomnoml.
- A report under a name of its own (`reportName`) is linked in the web UI.
- The web UI shows the source of a type also when the workspace fixes a state (`commit:`) and the project directory
  stands at another one: it reads the copy of the fixed state that the run analysed.
- Sources below a package folder named `out` (e.g. `adapter/out/...`) are found again, for the source view and for
  AsyncAPI files; only an `out` folder beside a build file counts as build output.
- The analysis report names a Gradle project outside the analysed folder without the local path of that folder, so
  reports checked in show no path of the machine they were made on.

## [0.1.0] – 2026-11-27

First public release: Maven plugin, command line and web UI; roles from DomainLifeCycles, jMolecules and
`dddlens.yaml`; domain, adapter, sequence and system diagrams; report, architecture diff and model export; analysis
without a build, from sources and from git repositories; workspaces of several applications.

[0.2.0]: https://github.com/frankkimm/dddlens/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/frankkimm/dddlens/releases/tag/v0.1.0
