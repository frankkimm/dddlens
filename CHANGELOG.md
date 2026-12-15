# Changelog

All notable changes to dddlens. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), the
versions [Semantic Versioning](https://semver.org/); as long as the version is 0.x, configuration format and API may
still change.

Changes are collected under the next version, marked _unreleased_; the release puts its date there. The release
workflow takes the section of the tagged version as the text of the GitHub release.

## [0.4.0] – 2026-12-15

### Highlights

- **Start in one line:** `java -jar dddlens-<version>.jar ui` – one start artifact of 4.3 MB from Maven Central that
  loads the rest on demand, and an offline archive `dddlens-<version>-full.zip` for networks without Maven access.
- **System view with interface contracts:** OpenAPI descriptions become contracts of the system with providers, users
  and deviations from the code; the boxes of the system diagrams are outlined in the color of their system.
- **More found in real code:** REST classes outside the adapter packages and with inherited `@Path`, REST clients in
  services of layered applications, clients completed from specifications, classes recognised by the supertypes of
  libraries.
- **Seen at a glance:** screenshots of the web UI in light and dark, a slim overview and „Start in one line“ in the
  README and on the GitHub Pages, and a gallery of public DDD and hexagonal projects documented by dddlens.
- **Sharper findings:** the system view lists the findings of the system, a failed overview is named as such, duplicate
  keys in configuration files are rejected.

### Added

- **Catalogue locations by web address.** A `Location` of the Backstage catalogue may name its files by the address
  of their web view on GitHub, GitLab or Bitbucket Data Center; dddlens fetches the repository at that state over
  `deployments.repositories`. An address that cannot be read is the finding `catalog-reference-missing`
  (`DDDLENS-179`) naming the address and the key to map it.
- **Links of the catalogue.** The catalogue card of an application shows the links of its product system and business
  area; the catalogue tables of the Web UI, the system page and the system report have a column „Links“. The page
  model takes cells of several parts (text and link), cells of one part are written as before.
- **REST classes outside the adapter packages.** A Jakarta REST class is recognised also when only an own interface or
  superclass declares `@Path`, e.g. an interface generated from a description of the interface; its interface is
  offered and clients of other applications find it. The profile `hexagonal-application` takes such classes outside
  the packages of the layers as `PRIMARY_ADAPTER` and notes them (`DDDLENS-153`) unless `adapters.in.package` covers them.
  The proposed configuration puts their root package into the scope (it can be narrowed by hand). With the profile
  `hexagonal` such a class gives `adapters.in.package`, without role and outside the scope; proposals of such
  applications can therefore differ from earlier versions.
- **Specifications of HTTP operations as contracts of the system.** An OpenAPI description under
  `applications[].apis`, under the new key `applications[].consumesApis`, read by a frontend or named by an `API`
  entry of the catalogue (`spec.definition`) becomes a contract: who provides it (named, or, when nobody is named,
  carrying out the most of its operations by their paths, at least half of them), who uses it (clients, steps of processes, frontends, and the applications that name it under
  `consumesApis`, marked as declared) and where the code deviates from it. Operations are matched with and without the
  base path of the server, with `pathPrefix` and by `operationId`. New findings: `contract-operation-without-endpoint`
  (`DDDLENS-184`), `endpoint-without-contract` (`DDDLENS-185`), `contract-unused` (`DDDLENS-186`),
  `contract-without-provider` (`DDDLENS-187`), `contract-ambiguous` (`DDDLENS-188`) and
  `consumed-contract-without-client` (`DDDLENS-191`) and `provider-ambiguous` (`DDDLENS-192`) for several
  applications that carry out the same largest part of an unnamed specification, but not all of it. The system page has a section „Interface specifications“,
  `system.json` the list `apiContracts`; the Web UI shows providers, users and deviations on the page
  of a specification and links it from interfaces, relations and the catalogue. In source mode the operations of a
  client whose generated interface is missing come from the specification whose tag names it: first from those under
  `consumesApis` of the application, then from those its component in the catalogue consumes, then from all known
  ones, also of the catalogue and the frontends; if several of one level do, from the one that describes the missing
  interfaces of all clients of the application, as one run of a generator makes them. The finding
  `api-description-not-evaluated` (`DDDLENS-182`) of the previous snapshots is gone. Example `system-contracts`.
- **REST clients outside outbound adapters.** A MicroProfile REST client or a Spring `RestClient`/`WebClient` used
  in a service of a layered application is connected like one in an adapter; its operations come from the interface
  it extends. A client without provider in the workspace names its `configKey` in the finding, and its open end in
  the system diagrams carries the `configKey` as name of the partner system (`bank?` instead of `BankRestClient?`),
  for clients in adapters and in layered applications alike. Examples `library-layered-clients` and `library-stock`.
- **Systems of the boxes.** The new key `system` of applications, frontends and external systems names the system a
  box belongs to; without it dddlens takes `spec.system` of the component of the same name in the catalogue. The
  context map, the component diagram (nomnoml and PlantUML), the Web UI and the page of the overview draw the outline
  of each box 3 px wide in the color of its system and name the systems with their title in a legend; the fill keeps
  showing kind and classification. The eight colors differ clearly in hue (blue, orange, green, purple and red first,
  then teal, magenta and olive) and keep a contrast of at least 4.5:1 on every fill of the boxes. `system.json` lists the systems under `systems` and the system of each participant and
  frontend. New findings: `system-differs-from-catalog` (`DDDLENS-189`) and `system-colors-repeated`
  (`DDDLENS-190`). Workspaces without systems look as before. Example `system-groups`.
- **Failed system overview.** `dddlens-run.json` keeps how the system overview of the last run of all applications
  ended; the Web UI names the cause in the full run and marks the system view as outdated. `ui --run-only` reports the
  outcome as the command line does and ends like the command line: with 1 if an application failed, the overview could not be written or has error findings.
- **Findings of the system in the Web UI.** The system view lists the findings of the system overview with the columns
  of the system page; those about deliveries and catalogue are collapsed in a group of their own that links to the
  operations view.
- **Client target by coverage.** A client that matches interfaces of several applications is connected with the only
  one offering all its operations; the note `client-target-by-coverage` (`DDDLENS-183`) names the others and how many
  operations they offer. Otherwise it stays `ambiguous-client`.
- **Offline archive.** Every GitHub release carries `dddlens-<version>-full.zip`: the start artifact, `bin/dddlens`
  and `bin/dddlens.cmd` and a Maven repository with the web UI, the command line, the renderers, the module for
  deliveries and the native libraries of Helm for Linux, Windows and macOS. Unpacked anywhere it starts without
  network and downloads nothing of dddlens.
- **Command line in the container image.** `dddlens` is on the `PATH` of the image: `docker exec … dddlens run …`,
  `kubectl exec … -- dddlens run …`. The build of `dddlens-image` resolves web UI and command line offline from the
  repository of the image and stops if anything is missing.

### Changed

- **One start artifact.** dddlens starts with `java -jar dddlens-<version>.jar` (Maven Central
  `de.kimmlingen.dddlens:dddlens`, about 4 MB): `ui` starts the web UI, every other command the command line, without
  arguments it shows the help (exit code 2). The first start loads the web UI or the command line through Maven with
  the mirrors and proxy of `settings.xml` and remembers the class path in `launcher/<version>/` of the central folder;
  later starts need no network, a missing jar is loaded once again. `dddlens-ui` is no longer an executable jar and
  the zip of the command line is gone:

  | Up to 0.3.0 | From 0.4.0 on |
  |---|---|
  | `java -jar dddlens-ui-<v>.jar <workspace> [options]` | `java -jar dddlens-<v>.jar ui <workspace> [options]` |
  | `java -jar dddlens-ui-<v>.jar` (without workspace) | `java -jar dddlens-<v>.jar ui` |
  | `bin/dddlens <command> …` from `dddlens-cli-<v>-bin.zip` | `bin/dddlens <command> …` from `dddlens-<v>-full.zip`, or `java -jar dddlens-<v>.jar <command> …` |
  | download `de/kimmlingen/dddlens/dddlens-ui/<v>/dddlens-ui-<v>.jar` | `de/kimmlingen/dddlens/dddlens/<v>/dddlens-<v>.jar` |
  | start scripts of `dddlens install` (on the fat jar or the zip) | run `java -jar dddlens-<v>.jar install` again; the scripts call `dddlens-<v>.jar`, and the old scripts `bin/dddlens-ui` and `bin/dddlens-ui.cmd` are removed when dddlens wrote them (files of your own stay) |
  | `docker run … dddlens-ui:<v> <workspace> …` | unchanged |
  | Maven plugin `de.kimmlingen.dddlens:dddlens-maven-plugin` | unchanged |

- **Smaller release.** Full Javadoc only for `dddlens-spi` and `dddlens-java`, the other modules carry a Javadoc jar
  with a pointer to the documentation and the sources; Javadoc without web fonts; checksums MD5 and SHA-1 only. The
  release workflow counts and measures the bundle for Maven Central before uploading it.
- **Licences of the deliveries.** `NOTICE` describes the deliveries of 0.4.0. The start artifact merges the NOTICE
  texts of the libraries it bundles into one `META-INF/NOTICE` and carries their licence texts in
  `META-INF/licenses`; the offline archive lists every library of its repository with its licence in
  `THIRD-PARTY.txt` at its top.
- **Chart in the version of dddlens.** The chart `charts/dddlens` and its image tag carry the version of dddlens; the
  release sets them.

### Possibly incompatible

- In `strict` mode the new warnings `contract-operation-without-endpoint` (`DDDLENS-184`), `contract-ambiguous`
  (`DDDLENS-188`), `consumed-contract-without-client` (`DDDLENS-191`) and `provider-ambiguous` (`DDDLENS-192`) can
  fail a run that passed before. A
  description only frontends read gives neither 184, 185 (`endpoint-without-contract`) nor 188 for several endpoints
  of one operation; it gets at most the notes 186 and 187. In source mode a client whose generated interface is
  missing can get 188 when several descriptions, also those of frontends, describe that interface.
- The finding `api-description-not-evaluated` (`DDDLENS-182`) is gone; its code is not given again.
- Workspaces whose catalogue names `spec.system` for its components now draw the outlines of their boxes in the color
  of the system and get a legend.
- REST clients outside outbound adapters are new relations; without provider in the workspace they are the warning
  `unmatched-client` as in adapters, and they can be `ambiguous-client` or meet `no-http-endpoints`.

### Fixed

- On the architecture page the diagrams of the single inbound and outbound adapters are embedded like those of the
  aggregates, each with its heading and picture linked to its page, in HTML, Markdown, AsciiDoc and the web UI;
  before, they were only a list of links, and in the web UI the linked nomnoml pages stayed empty.
- The system report (`system/index.html`) leaves out sections without content; before, e.g. the contracts showed only
  a header row when no contract has a message channel.
- A REST client that extends an interface outside the base package of the application, e.g. generated into a library
  or another package, takes the HTTP operations of that interface; before, it had none (`no-http-endpoints`).
- A local path as `url` of a `repository` (of an application, a frontend or a source of processes), e.g.
  `../shop-web`, is read relative to the workspace file; before, git read it relative to the copy and the fetch failed.
- A label with square brackets, e.g. the type `[Checkout] Place Order` of an action of a store, broke the nomnoml
  picture of the route (`image-not-rendered`); the brackets are now escaped and shown unchanged.
- An inbound adapter that extends or implements a missing type directly, e.g. an interface generated from an
  OpenAPI description, is named under Open (`interface-unresolved`) with the missing type and the advice to add its
  artifact to the class path; before, its interface was lost without a word.
- The catalogue names the product system of an entry by its title (else by its name), and the links of an entry
  keep the order of the catalogue file instead of being sorted, in the pages, the report and the web UI.
- In the properties of the web UI a reader whose class is not in the model of the application, e.g. in an ignored
  package, is shown as text instead of a link to a missing page.
- **Possibly breaking:** a key given twice in the same section of a configuration or workspace file is rejected
  like an unknown key (`DDDLENS-001` resp. `DDDLENS-004`, with file, line and key); before, the last value counted
  without a word. Files with such keys now stop the run until one of the keys is removed.
- `mvn clean` deletes the read-only Git objects that acceptance tests and probes leave (maven-clean-plugin 3.5.0
  with `force`).
- The origin of a configuration value names the file of the analysed module, also for sources compiled by dddlens and
  classes read from archives, and links it to the Git host; before, a second module with a file of the same name left
  the bare file name.
- The container image creates `tmp` in the central folder before Java starts, so that an empty volume works.
- The keys of `limits`, `requests` and selectors of a delivery are written in a fixed order, so that the same
  delivery gives the same pages, tables and export.
- `dddlens install` removes the old start scripts `bin/dddlens-ui` and `bin/dddlens-ui.cmd` when dddlens wrote them.
- The probes of the web UI take the fallback of the Maven repository from `DDDLENS_PROBE_M2_TAIL`.
- A fixed `commit:` analysed in a copy of its own links to the repository of the project folder (`origin`), no
  longer to the local folder the copy was cloned from; the links into the sources work again.
- The line of the system overview on the console names its folder only if the overview was written there and calls an
  overview written with error findings `written – N error finding(s)` instead of `failed`, also on the entry page and
  in the summary; the Web UI
  writes each line once and names a failed overview in the head of the run instead of failed applications.

### Documentation

- A slim overview image for narrow screens at the top of the READMEs and the GitHub Pages, with „Start in one line“;
  the detailed overview, brought up to date (one small jar, contracts and catalogue, systems, state in Git), moves
  further down as „The whole picture“; new features „Git is the memory“ and „Distribution“.
- Screenshots of the web UI in light and dark (system, process, operations, use case, aggregate) in the README and on
  the GitHub Pages, written reproducibly by `dddlens-ui/src/main/web-app/e2e/screenshots.mjs`.
- „See it on real projects“ at the top of the READMEs and the GitHub Pages links the
  [gallery](https://frankkimm.github.io/dddlens-showcase/) of public DDD and hexagonal repositories; the introduction
  says that the code need not be textbook DDD; DomainLifeCycles is linked by its project site.

## [0.3.0] – 2026-12-13

### Added

#### BPMN processes

- **Process models.** dddlens reads the BPMN 2.0 models of an application (`*.bpmn`, `*.bpmn20.xml` among its
  classes and resources, in archives, and from further sources the workspace names under `applications[].processes`:
  folders, copies of repositories, artifacts). Models with the same process identifier, or else the same name, are
  versions of one process; the deployed version leads. New extension kind `PROCESS_MODEL` for the dialect of an
  engine; shipped is `process-zeebe` (Camunda 8). Documents with a document type are rejected.
- **Binding to the code.** The technology `java-zeebe` finds the job workers of the Java client and the Spring SDK
  (annotation, registration, also over implementations of an interface), deployments, published messages, started
  processes, thrown errors, set variables and named elements; the section `processes` of `dddlens.yaml` describes
  workers and deployments of a project of its own by configuration keys. Performers become inbound adapters. New
  findings `DDDLENS-140` to `DDDLENS-152` (step without code, performer without step, open work type, missing called
  process, message without sender, unused and unknown errors, unknown element, unset variable, incomplete model, not
  deployed process, unreadable model, unused pattern).
- **Messages, errors and variables.** The report, the architecture page and the process page connect the messages of
  a process with the code publishing or correlating them and with the channel or contract channel they go through
  (by name, or assigned under `processes.messages`; the web app writes the entry with *Assign a channel …*), the
  errors with the code throwing them and the variables with the elements and code reading and writing them.
- **Process pictures.** Static outputs show each model as drawn by its modeller, rendered with bpmn-js in the new
  module `dddlens-renderer-bpmn` (cached in `cache/bpmn` of the central folder, `~/.dddlens` or `DDDLENS_HOME`;
  `--no-cache` renders again); a model without a drawing of its own (BPMNDI) gets no picture, and its page in the web app says why.
- **Process map.** The system overview gets a diagram `system-process-map` and a section *Process map*: the
  processes in a column per application, the applications performing their steps and those they call, the processes
  a call activity starts and the processes their messages reach, also over the clients an outbound adapter uses;
  `system.json` carries them as `processLinks`.
- **Web app.** Process list and process page per application with the model in a viewer (versions, markers, a click
  on a step opens its page; a large model starts readable at its upper left corner, a model without drawing says
  why), step pages with the chain from performer to use cases, ports, adapters and their ends (the ports from the
  relations of the performer, also when one use case interface serves all steps),
  open performers with a proposal for `processes.workers`, the process map of the system under *System views*, and
  search for processes, steps, messages, errors, work types and performers.
- **Reached over channels.** A performer of a step also reaches the applications that receive from a channel its
  code sends on, through all it depends on; the process map, the process page, the step chain, the web app, every
  diagram language and `system.json` show them as they show the applications reached over interfaces. The export
  lists the channels per performer under `processes.sends[]`.
- **Calls across applications.** A run of the whole workspace binds the processes of all applications against each
  other. A call activity starting a process of another application raises no finding and leads to it on the process
  page, in the viewer, on the page of the element and on the process map (`processes.called[]` in the export);
  `DDDLENS-143` remains for a process found nowhere in the workspace. `page:` links may carry an anchor.
- **Where a process runs.** A deployed process names the environments its application is delivered to, with delivery,
  chart, release and namespace, on its page, on the process map, in the web app and in `system.json`
  (`processLinks[].deliveries`); each environment leads to the tree of resources there.
- **Systems a step calls.** Each step names the applications, partner systems and channels the code of its performer
  calls over ports, adapters and clients ("Calls: ledger"), with the client, the application page and the sequence
  diagram of the use case: on the process page, in the web app (selected element, list of steps, step page, note at
  the element in the drawing), in the search, as an edge process → system on the process map and in `system.json`
  (`processLinks[].stepCalls`).
- **A process of dddlens itself.** The new module `dddlens-process-worker` holds the Zeebe process "Architektur-
  dokumentation aktualisieren" (message start `commit-gepusht` with the workspace as correlation key, a nightly timer
  for documentation, analysis per application with error boundary, review by a user task, a called process for the
  sub-charts) and one worker per step that calls the web UI server of dddlens over REST. A host opens and closes the
  workers in its own process (`WorkerMain.open`); the self description shows it as an application of its own. The
  module is not part of the command line or the web UI.

#### Operations view

- **Running in an isolated network.** The image carries the modules, renderers and native libraries of Helm dddlens
  loads on demand in a Maven repository of its own. Every build of `dddlens-image` checks it offline, and so does the
  build of the image. The chart `charts/dddlens` takes the Maven settings with an internal mirror, Git access by token
  or SSH key with known hosts, internal chart repositories and certificate authorities of one's own from Secrets,
  configurations of the applications as ConfigMap,
  and `extraEnv`, `extraVolumes`, `extraVolumeMounts`
  ([kubernetes.md](docs/kubernetes.md#running-in-an-isolated-network)). Without network the log stays free of the
  warning of the Maven resolver about the missing host name, and the start of the image no longer warns about `cp -n`.
- **Configuration in the repository of the application.** `config: repo:<path>` names a `dddlens.yaml` in the
  repository of the application, in the copy of `repository` or in `directory` ([workspace.md](docs/workspace.md)).
- **Deliveries.** Argo CD definitions, Helm charts with their values per environment and plain manifests are read
  from Git and rendered locally; every resource is assigned to an application and keeps its file and line.
  Tree of resources per application and environment with icons, configuration values per environment,
  reachability from outside, network and mesh rules at the connections of the system diagram, the environment
  matrix grouped by product system and the comparison of two environments. See [docs/operations.md](docs/operations.md).
  New keys of the workspace file: `deployments` (`sources`, `repositories`, `environments`, `timeout`, `helm`,
  `buildDependencies`), `catalogs` and `applications[].deployment` (`images`, `charts`)
  ([workspace.md](docs/workspace.md#workspace-file), [operations.md](docs/operations.md#workspace)). New findings
  `DDDLENS-160` to `DDDLENS-181` (delivery not rendered, missing reference, values file not delivered, duplicated
  delivery, unassigned or ambiguous workload, property without value, workload without limits or probes, image
  without fixed state, service without workload, access without endpoint, exposed management endpoint, call without
  permission, permission without call, duplicated retry or timeout, interface only in the catalogue or only in the
  code, missing catalogue reference, catalogued image without workload, missing dependency chart).
- **Processes in the environments.** Below the environment matrix a table names per process of a delivered
  application the version that delivers it in each environment and marks a version that differs from the environment
  before; the process leads to its section on the page of the application, each cell to the tree of resources. The
  tree shows the processes of the application as cards, `system.json` names them per delivery (`processes`) and the
  search finds a process also in the environments it is delivered in.
- **Docker Desktop in the mode kind.** `dddlens-ui/src/main/docker/load-into-cluster.sh` loads the image built
  locally into the nodes of Docker Desktop in the mode kind or into a cluster of kind, where the pod otherwise ends
  in `ErrImageNeverPull` ([kubernetes.md](docs/kubernetes.md)). Where Docker Desktop hides the containers of its
  nodes, the script says to turn on *Show system containers* instead of loading nothing. The guide names `helm` and
  `kubectl` as prerequisites.
- **All properties per environment.** The properties per environment take every key the code reads
  (`@ConfigProperty`, Spring `@Value`, `@ConfigMapping`) and every key `application.yaml`/`.properties` fills
  with a placeholder, not only those of channels. „Read by“ names channel or class and member; a key with a default
  in the code no longer counts as without value. New in `model.json`: `adapters.configuration`; in `system.json`:
  `deployment.properties[].readers` and the source `DEFAULT`.
- **Links to every origin of a property value.** Each property per environment links where its value comes from. That
  covers the line of `application.yaml`/`application-<profile>.yaml`/`.properties` in the sources of the application,
  together with the default of a `${…:default}`. It also covers the entries of the chart's templates the value passes
  (the variable of the workload, the key of the ConfigMap or Secret), the line of the values file that wins, and the
  member that reads the property. Links lead to the Git host at the analysed commit, with the line. They appear on the pages (new column „Configuration file“), in the Web UI (flow of the value, „↗“
  next to the reader) and in `system.json`. In `system.json` the `place` names the file by its path in the
  repository, and the new field is `entries`. In `model.json` the new field is `application.revision.repository`.
- **Operations in the reachability.** An operation reached from outside leads to its offered interface, the operation
  marked and focused; the page of the application links it to the section of the interface. The search finds the
  endpoints of offered interfaces as operations with their method. Paths match whatever the names of their
  placeholders and with a prefix of the application or a gateway, see [operations.md](docs/operations.md#operations-reached-from-outside).
- **Many environments.** From 8 environments on the environment matrix and the processes in the environments
  have one row per environment, grouped by cluster, start of the name or folder of the definitions; the groups open
  and close in the web UI and in the HTML pages, Markdown shows a title per group. See
  [docs/operations.md](docs/operations.md).
- **Fetching dependency charts.** A run fetches the missing dependency charts of a chart once into its copy, like
  `helm dependency build` with the configuration of Helm of the user, and renders them along; a failure names its
  reason (unreachable, unauthorized, unknown chart, timeout) in the finding `chart-dependency-missing`.
  `deployments.buildDependencies: false` and the settings of the web UI switch it off; the tree offers fetching on
  demand. See [docs/operations.md](docs/operations.md).
- **Backstage catalogue.** `catalog-info.yaml` with Component, System, Domain, API and Location; owner, lifecycle
  and interfaces on the pages; the interfaces of the catalogue are compared with those of the code.
- **Deliveries in the architecture diff.** Charts, images, values and resources per environment between two states.
- **Charts and plain manifests named in the workspace file.** `deployments.sources[].charts` delivers charts without
  an Argo CD definition, also a folder or a single file of plain manifests such as the rules of a service mesh.
- **Proposed deliveries.** `dddlens analyze` and the wizard of the web UI propose the section `deployments` from the
  Argo CD definitions or the Helm charts found in the projects.
- **dddlens in Kubernetes.** Container image of the web UI (profile `container`, base image of your own with
  `apt-get`, `apk` or `microdnf`; Graphviz, git and the certificates included) and the chart `charts/dddlens`. See [docs/kubernetes.md](docs/kubernetes.md).

#### Central folder

- **One folder per computer.** Settings, the log of the server, start scripts and all caches of dddlens lie in
  `~/.dddlens`, or in the folder the system property `dddlens.home`, the environment variable `DDDLENS_HOME` or the
  settings name. Native libraries and GraalJS resources are unpacked there once, Helm keeps its downloads there, and
  leftovers of aborted runs in the folder for temporary files are removed at the start.
- **This computer in the web UI.** The settings show the central folder, the size of its caches with *Clear cache*,
  the local Maven repository (changeable) and *Set up start scripts*; `dddlens install` does the same on the command
  line. dddlens shows how to add `bin/` to the `PATH`, but never changes it.
- **Container and chart.** The image uses `/var/lib/dddlens` as central folder on a volume, with the local Maven
  repository, the temporary files and `XDG_CACHE_HOME` below it; the chart puts it on its volume (`home.path`).

### Changed

- **Images by default.** Without `output.formats` dddlens now writes `[nomnoml, plantuml, html, svg]`, so the
  first run already shows pictures; the same holds for the system output of a workspace and for the configurations
  `dddlens analyze` and the wizard propose. `svg.sources` defaults to `[plantuml, nomnoml]`, also when `svg` is
  named without sources. To switch images off, name the formats without `svg`, e.g. `formats: [nomnoml, plantuml, html]`
  ([rendering.md](docs/rendering.md#images)).

- **Value tracing.** The Java analysis follows a value also into the return values of a method without parameters
  (once per implementation of an interface), into components of records passed to a constructor, into the keys of
  maps and from a parameter to the arguments the class hands to it, e.g. a helper that registers a worker per job
  type; used for work types, error codes and variables.
- **Extension points 0.3.** `SpiVersion.CURRENT` is 0.3; extensions built for 0.2 must be rebuilt against it. New
  kinds of extensions: `DEPLOYMENT` (descriptions of deliveries and the resources they create), `CATALOG`
  (entries of a software catalogue) and `PROCESS_MODEL` (the dialect of an engine in process models,
  `ProcessModelExtension`); a technology of Java gets the hook `processes(JavaCode)` for the performers of steps and
  what its code does with processes ([extensions.md](docs/extensions.md#version-of-the-extension-points)).

### Fixed

- **No folders of the machine in the outputs.** A place in the sources without a known Git host stays text on the
  pages, in the catalogue and in the drawings instead of linking a `file:` address of the local copy. A BPMN model
  found among the classes compiled from the sources in a temporary folder (`source: sources`) names its file among the
  resources of the project and links to the Git host like the other models
  ([documentation pages](docs/documentation-pages.md#links-into-the-sources)).
- **Pages work without internet access.** The diagram pages of the outputs loaded nomnoml and graphre from
  cdn.jsdelivr.net and stayed empty without internet access, e.g. in a closed network or a cluster. dddlens now
  writes both scripts with their licence texts into the folder `assets` next to the outputs, and the pages load them
  from there; the web UI serves them. No generated page loads scripts, style sheets, images or fonts from the net.
- **A run without build through the API follows the workspace file.** `POST /api/command/runs` with `build: false`
  and without `source` analysed the compiled classes only, even where the workspace file sets `source: sources`
  for an application; it now takes the source the workspace file sets, as `dddlens run --no-build` does.
  `source: classes` still reads only the classes.
- **Way from an application to its system.** After a run of all applications of a workspace, the pages of each
  application link the overview of the system it belongs to: the overview in the browser (`index.html`) and the
  architecture page name it below the title or in the overview table, and the documentation pages of the workspace
  link the application page to the overview page of the system. The link appears only once the overview was written,
  so a failed system overview or a run of selected applications leaves no link into nothing. Before, an application
  documented in a workspace of its own (as in the showcase) could not reach its system overview with its contract
  channels.
- **Search finds every kind of element under its own heading.** The search of the web UI (Ctrl K) listed frontends,
  routes, components and services, descriptions of interfaces, their operations and contract channels under the
  heading "Types"; each kind now has its own heading. Messages and operations of contract channels are kinds of their
  own, noted with their channel and leading to it, instead of hits of the channel. Channels found in the code and
  external systems of the workspace file are found even when no use case reaches them. Every kind of element needs a
  heading and a page to go to, or the build fails.
- **Adapters outside the scope have a page.** Use case, interface and step pages link the adapters of an application
  also when the scope of the analysis leaves them out; their page showed "unknown type" and now shows the source and
  the relations without roles.
- **Unresolvable types in signatures of clients and ports.** A generated model missing from the class path, e.g. of
  an API whose specification is not built, no longer stops the analysis of the adapters; the operation names the type
  by its simple name.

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

[0.4.0]: https://github.com/frankkimm/dddlens/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/frankkimm/dddlens/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/frankkimm/dddlens/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/frankkimm/dddlens/releases/tag/v0.1.0
