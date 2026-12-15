# Documentation from outside: workspace files

A workspace file describes several applications for dddlens. dddlens builds them if asked to, resolves their
modules as Maven artifacts and documents every application into an output directory of its own, without any change
to the applications: no plugin in their POMs, no file in their repositories. An entry page `index.html` next to the
workspace file links all results.

`dddlens analyze` proposes the configurations of the applications of a workspace file; see [analysis.md](analysis.md).

Two accesses run a workspace file with the same outputs:

- the **command line** `dddlens run` (start artifact `dddlens-<version>.jar`, see [Command line](#command-line)),
- the **Maven goal** `dddlens:workspace`, which needs no project.

The goal `dddlens:diagram` inside a build stays as it is; for the same classes it writes the same files.

## Workspace file

```yaml
version: 1
applications:
  - name: order-service
    version: 1.4.0                                   # optional; version of the artifacts without one
    analysis:                                        # required, at least one artifact
      - com.example:order-domain
      - com.example:order-application
    classpath:                                       # optional; only to resolve types, e.g. for adapter diagrams
      - com.example:order-adapter-in-rest
      - com.example:order-adapter-out-jpa
      - com.example:shared-kernel:2.3.1              # own version
    config: ../order-service/dddlens/dddlens.yaml    # optional; default: order-service/dddlens.yaml
    output: order-service                            # optional; default: order-service/
    build:                                           # optional
      directory: ../order-service                    # project folder the command runs in
      command: mvn clean install -DskipTests
      timeout: 20m                                   # optional; default of the run (30m)
    strict: false                                    # optional
```

| Key | Required | Type | Meaning |
|---|---|---|---|
| `version` | yes | number | format version; only `1` |
| `applications` | yes | list | at least one application |
| `applications[].name` | yes | text `[A-Za-z0-9._-]+` | unique; default name of the configuration and output folder |
| `applications[].version` | no | text | version of the artifacts that do not name one |
| `applications[].analysis` | yes, unless `directory` or `repository` | list of `g:a[:v]` | artifacts whose classes are analysed; with a project the modules analysed, by default all modules with sources |
| `applications[].classpath` | no | list of `g:a[:v]` | further artifacts for the class path |
| `applications[].config` | no | path | the `dddlens.yaml` of the application, relative to the workspace file; with the prefix `repo:` a path in the repository of the application (`config: repo:src/dddlens/dddlens.yaml`): in the copy of `repository`, else in `directory`; a run of a fixed state takes it from that state. `repo:` fetches nothing of its own: it reads the copy dddlens keeps of the repository anyway (clone, then fetch), with the access of the Git configuration (in a cluster from a Secret); offline the state of that copy counts |
| `applications[].output` | no | path | output directory; unique |
| `applications[].build.directory` | if `build` | path | project folder the command runs in |
| `applications[].build.command` | if `build` | text | command, run by the system shell |
| `applications[].build.timeout` | no | duration (`90s`, `20m`, `1h`, `1h30m`) | time limit of the build |
| `applications[].strict` | no | boolean | as the plugin parameter `strict` |
| `applications[].directory` | no | path | project directory with the root `pom.xml` or a Gradle build or project; with `repository` a folder inside the copy ([sources.md](sources.md#gradle-projects)) |
| `applications[].source` | no | `auto`, `classes`, `sources` | classes of the build or sources of the project; default `auto` ([sources.md](sources.md)) |
| `applications[].repository` | no | `url` and `commit` (full hash) or `tag` | repository that dddlens fetches at this state ([sources.md](sources.md)); a local path as `url` is relative to the workspace file |
| `applications[].commit`, `applications[].tag` | no | full hash or tag | with `directory`: the fixed state that every run analyses, in a copy of its own below `checkouts`; the project directory stays as it is. A project directory at that commit without local changes is taken itself, with its classes. The directory must be the root of a git repository. Recording a run writes the analysed commit here (a tag stays); `--current` analyses what the directory has checked out |
| `applications[].basePackage` | no | package name | base package the analysis takes instead of determining it, e.g. when the repository also holds libraries of its own; a `--base-package` given on the command line wins |
| `applications[].excludeModules` | no | list of artifacts | modules of the project (`directory` or `repository`) that are neither analysed nor on the class path and do not appear among the modules, e.g. a module for local experiments; an excluded module that collects others excludes them too |
| `applications[].apis` | no | list of paths, URLs or `artifact:` coordinates | OpenAPI and AsyncAPI descriptions the application carries out or uses, recognised by their content; a jar with `META-INF/openapi.yaml` or `META-INF/asyncapi.yaml` ([events.md](events.md#asyncapi-as-contract)). AsyncAPI descriptions take effect; an OpenAPI description becomes a contract of the system with the application as its declared provider ([Specifications as contracts](#specifications-as-contracts)) |
| `applications[].consumesApis` | no | list of paths, URLs or `artifact:` coordinates | OpenAPI descriptions the application uses, in the same forms as `apis`; the application is listed as declared user, its clients are checked against the description, and without a client calling it the finding `consumed-contract-without-client` (DDDLENS-191) is written |
| `applications[].processes` | no | list of paths, `repository` with `url` and `commit`/`tag` (optional `directory`), or `artifact:` coordinates | further sources of BPMN models of the application, e.g. the repository of its modellers ([processes.md](processes.md#where-the-models-come-from)) |
| `applications[].channels` | no | list of `key` and `contract` | assigns a channel of the code (configuration key or name) to a contract channel, where message type and address do not decide; written by _Fix …_ in the web UI ([events.md](events.md#assigning-channels)) |
| `applications[].deployment` | no | `images`, `charts` | images and charts of the application, only when catalogue and image name are not enough to assign the resources of its deliveries ([operations.md](operations.md)) |
| `applications[].system` | no | text `[A-Za-z0-9._-]+` | the system the application belongs to, e.g. a product system of the catalogue; wins over `spec.system` of its component in the catalogue ([Systems of the boxes](#systems-of-the-boxes)). Not to be confused with the top-level block `system`, which configures the overview |
| `checkouts` | no | path | folder for fetched repositories; default `.dddlens/repositories` |
| `deployments` | no | `sources`, `repositories`, `environments`, `timeout`, `helm`, `buildDependencies` | how the applications are delivered: Argo CD definitions or charts with values per environment, read from Git and rendered locally ([operations.md](operations.md)) |
| `catalogs` | no | list of paths | further files of a software catalogue (Backstage `catalog-info.yaml`) besides the one in the folder of each application ([operations.md](operations.md)) |
| `ui.recording` | no | `true`, `false` | web UI only: record a full run as one commit; default `true` |
| `ui.quickRun` | no | `true`, `false` | web UI only: run an application quickly after a correction; default `true` |
| `ui.commitMessage` | no | text | web UI only: template of the commit message with `{applications}`, `{revision}`, `{workspace}` |

Rules:

- Relative paths are relative to the folder of the workspace file.
- Unknown keys, wrong types and missing required keys are rejected with `DDDLENS-004`, line and column.
- So are duplicate names, duplicate output directories, an artifact without version in an application without
  version and a coordinate in another form than `groupId:artifactId[:version]`.
- An output directory inside the project folder of an application is only allowed if `output` names it explicitly.
- `output.directory` of the `dddlens.yaml` is ignored; `output` of the workspace file or its default decides.

### Artifacts and class path

The artifacts are resolved with Maven's rules and the user's Maven settings: local repository, mirrors, servers and
the repositories of active profiles from `~/.m2/settings.xml`; inside the Maven goal those of the running session.
Compile and runtime dependencies are resolved transitively. The dependency management of the requested artifacts,
including imported BOMs, applies to the whole resolution, as in a module of the same build that depends on them.
The artifacts under `analysis` are analysed in the order of the file; all others form the class path.

To document an application exactly like its own `dddlens:diagram` module, name the artifacts of its `<artifacts>`
under `analysis` and the further dependencies of the module under `classpath`.

## Command line

The start artifact `dddlens-<version>.jar` (Maven Central `de.kimmlingen.dddlens:dddlens`, or a GitHub release)
starts the command line with every first argument but `ui`, which starts the web UI. Java 25 is needed.

- **First start.** It loads the command line of its version through Maven, with `~/.m2/settings.xml`: in a company
  network a mirror of the repository manager (`<mirrorOf>*</mirrorOf>`), the proxy and the servers with their
  credentials apply as in every Maven build (`-Dmaven.settings=<file>` names other settings, `-Dmaven.repo.local`
  another local repository). It remembers the class path in `launcher/<version>/` of the central folder.
- **Later starts** read the remembered class path and need no network. If a jar of it is gone (e.g. a cleaned local
  repository), it resolves once again; without network it names the missing file and stops with exit code 1.
- **Settings of the computer.** `home` and `mavenRepository` in `settings.yaml` of the central folder apply to the
  start artifact as well; `-Ddddlens.home` and `DDDLENS_HOME` come first.
- **Without Maven access** the offline archive `dddlens-<version>-full.zip` of the GitHub release holds everything:
  unpack it anywhere and run `bin/dddlens` (`bin\dddlens.cmd` on Windows); it takes its libraries from `repository/`
  next to it and downloads nothing of dddlens. `THIRD-PARTY.txt` at its top lists every library of that repository
  with its license ([NOTICE](../NOTICE)).
- `java -jar dddlens-<version>.jar install` writes the start scripts `dddlens` and `dddlens.cmd` into `bin/` of the
  central folder; with that folder on the `PATH` the command is `dddlens`. Further JVM options go into `DDDLENS_OPTS`.

```text
dddlens run [<workspace-file>] [options]
java -jar dddlens-<version>.jar run [<workspace-file>] [options]
```

| Argument / option | Default | Meaning |
|---|---|---|
| `<workspace-file>` | `./dddlens-workspace.yaml` | workspace file |
| `-a`, `--application <name>` (repeatable) | all | only these applications |
| `--no-build` | off | run no build commands; analyse the installed artifacts |
| `--current` | off | analyse what the project directories have checked out, also where the workspace file fixes a commit or tag |
| `--build-timeout <duration>` | `30m` | time limit of builds without their own |
| `-v`, `--verbose` | off | pass the build output on line by line |
| `--local-repository <path>` | from `settings.xml` | other local Maven repository |
| `--settings <path>` | `~/.m2/settings.xml` | other Maven settings |
| `--source <auto\|classes\|sources>` | as in the workspace file | read classes or sources for all applications ([sources.md](sources.md)) |
| `--checkouts <directory>` | `.dddlens/repositories` next to the workspace file | folder for fetched repositories |
| `--no-fetch` | off | fetch no repositories; use existing copies only |
| `--no-cache` | off | render the images of BPMN models again instead of taking them from `cache/bpmn` of the central folder |
| `--plugin <coordinate\|jar>` (repeatable) | – | load an extension: Maven coordinate `groupId:artifactId:version` or a jar ([extensions.md](extensions.md)) |
| `--disable-plugin <id>` (repeatable) | – | switch an extension off by its identifier, e.g. `java-kafka` |
| `-h`, `--help`; `-V`, `--version` | – | help, version |

`dddlens install` writes the start scripts of the command line into `bin/` of the central folder of dddlens
(`~/.dddlens` or `DDDLENS_HOME`) and shows how to add that folder to the `PATH`; it never changes the `PATH` itself.
It needs the command line started from its archive. The web UI offers the same under *This computer*
([ui.md](ui.md#central-folder-dddlens_home)).

While the run is going on, every finished build and application stays as a line, as does every application read
only for the use case continuations and the system overview. On a terminal a status line below them shows the
running step, the elapsed time, how many items of the step are done and which one is being worked on (source files
compiled, classes read, images rendered) and, during a Maven build, the module being built; it is redrawn every
second, so that the time runs on during long steps, e.g. `[order-service] analysing ... 0m04s  212/340
com.example.order.domain.Order`. The web interface shows the same progress. Without a terminal (redirected output, CI)
there are no control characters: one line per step and, during long builds, a sign of life every 30 seconds. The
command line writes ASCII only, in the encoding of the console. A summary closes the run:

```text
dddlens - workspace /docs/dddlens-workspace.yaml
[order-service] build ok (1m12s)
[order-service] 42 files -> order-service/
[billing] build failed (exit 1, 0m31s)
[billing] failed - build: build 'mvn clean install -DskipTests' ended with exit code 1; see build.log
    [ERROR] COMPILATION ERROR ...
    ... (last 20 lines; complete: billing/build.log)
[shipping] 38 files -> shipping/ (3 warning(s))
[system] overview successful -> system/

Summary
  order-service  successful
  billing        failed - build: ...
  shipping       with findings - 3 warning(s)
  (system)       successful
Entry page: /docs/index.html
```

The line of the system overview names its folder only if the overview was written there; with error findings it
reads `[system] overview written - 2 error finding(s) -> system/`. `failed` stands only for an overview that could
not be written (`[system] overview failed - DDDLENS-007 ...`), without a folder.

### Exit codes

| Code | Meaning |
|---|---|
| `0` | every selected application documented (warnings allowed) |
| `1` | at least one application failed |
| `2` | invalid arguments or workspace file (`DDDLENS-004`); nothing processed |

### Copies of states

Fixed states and comparisons of two states of the code ([diff.md](diff.md)) keep a copy per commit in
`<checkouts>/states/<project>-<sign>/<commit>`, cloned from the project repository, with the outputs of their builds
and analyses, so that they are used again. `dddlens clean` lists them with size and last use and removes them:

| Option | Default | Meaning |
|---|---|---|
| `--workspace <file>` | `dddlens-workspace.yaml` | workspace file |
| `--older-than <age>` | every copy | only copies not used for this long, e.g. `30d`, `12h` |
| `--dry-run` | off | list what would be removed |
| `--all` | off | remove also the copies a fixed state of the workspace file points to; otherwise they stay |

A build in a copy runs the build command of the application, e.g. `mvn clean install`; an `install` puts the
artifacts of that state into the local Maven repository, as a build in the project directory does.

### Effective configuration

`dddlens config --effective [<workspace-file>] [<application>...]` builds the model of each application as a run does
and prints the configuration of the run: each entry with its origin (`file`, `convention:<id>`, the profile), the
conventions with switch and effect, and the entries of the file a convention covers
([configuration.md](configuration.md#conventions)).

| Option | Default | Meaning |
|---|---|---|
| `--format <yaml\|json>` | `yaml` | YAML with the origin as comment, or JSON with `value` and `origin` per entry |
| `--no-build` | off | use the existing artifacts |
| `--current` | off | what the project directories have checked out, also where the workspace file fixes a commit |
| `--source <auto\|classes\|sources>` | as in the workspace file | read classes or sources |

Exit code `0` if every configuration was shown, `1` if one could not be built, `2` on invalid input.

## Maven goal

```text
mvn de.kimmlingen.dddlens:dddlens-maven-plugin:<version>:workspace [-Ddddlens.workspace=<file>]
    [-Ddddlens.applications=a,b] [-Ddddlens.noBuild] [-Ddddlens.buildTimeout=20m] [-Ddddlens.verbose]
```

The goal runs in any folder, also without a POM. Progress and summary go to the Maven log with the same lines as on
the command line. If an application fails, the goal fails after all applications with the summary; an invalid
workspace file ends it at once. `-Ddddlens.skip` skips it.

## Failures

A failure stays with its application; the others are documented anyway. Each failed application names the step it
failed in: `configuration`, `build` (with the last 20 lines and the complete `build.log` in its output directory),
`resolution` (with the coordinates that cannot be resolved), `generation`, or `findings` (error findings, e.g. in
strict mode; the outputs are written all the same).

## Entry page

`index.html` next to the workspace file lists every application of the file in its order: name, result and
relative links to its diagram page and report, or to its build log after a failed build. In a run of only some
applications the rows of the others and the line of the system overview stay as an earlier page has them; without
one they are shown as *not run in this run*. The page has no time stamp and is not rewritten when its text stays the
same (line endings aside), so a run without change leaves no change behind. Above the table a line shows the outcome
of the system overview with a
link to its report.

Next to it, `dddlens-run.json` keeps how the last run of each application ended (successful, or the stage and the
message of the failure); applications not selected for a run keep their earlier entry. Under `system` it keeps how
the system overview of the last run of all applications ended: `SUCCESS`, or `FAILED` with the message when the
overview could not be written and the one of an earlier run stays (error findings of a written overview are no
failure). It names no time, so that the file stays the same for the same outcome. The [web UI](ui.md) reads it to
show failed runs and marks the system view as outdated with the message.

## System overview

After a run of all applications dddlens draws the system they form (a run of selected applications makes none and
leaves an earlier overview untouched). It writes into `system/` next to the workspace file:

| File | Content |
|---|---|
| `system-components.nomnoml`, `.puml`, `.html` | applications and external systems; every offered interface as lollipop of its application; every client as connection to the interface it uses; clients without target end in an open socket marked `?`, named after the partner system of the `configKey` of the client, else after the client |
| `system-context-map.nomnoml`, `.puml`, `.html` | bounded contexts and external systems, one arrow per pair from downstream (`D`) to upstream (`U`) with the short form of the kind (`ACL`, `CF`, `C/S`, `OHS`, `PL`, `SK`, `P`; `?` marks a suggestion) |
| `index.html` | report: the images of both diagrams (with `svg`, otherwise links to their pages), participants, connections with their source, relationships with kind, origin and evidence, findings |
| `system.json` | the same as machine-readable export, `formatVersion` 1, rules as for `model.json` |

Both diagrams have a legend top left: the kinds of boxes used (analysed application, application not analysed, front
end, partner system, database) and, in the component diagram, the kinds of connections (derived, declared, client
without matching interface, web user interface, message channel), in the context map `U`, `D`, the short forms used
and the mark of suggestions.

### Interfaces found in the code

dddlens finds the interfaces an application carries in its code, from classes and from sources alike
([sources.md](sources.md)), also without the section `adapters` in its `dddlens.yaml`:

| What | Recognised from | Shown as |
|---|---|---|
| Offered HTTP endpoints | Spring MVC (`@RestController`, `@Controller`, `@RequestMapping`, `@GetMapping` …) and Jakarta REST (`@Path`, `@GET` …) on the class, its methods and what they inherit; controllers and resources are found by their annotation, also outside `adapters.in.package`, and a resource also when only an own interface or superclass declares `@Path`, e.g. an interface the build generates from a description of the interface | one lollipop per controller or resource; method and full path of each endpoint in report and export. A mapping without HTTP method answers every method (`ANY`); placeholders such as `${api.prefix}` stay. Endpoints already offered through an implemented interface are not repeated |
| Web user interface | a `@Controller` method without `@ResponseBody` that returns a view name, a view or nothing | marked `(web)`; kind `web` in the export. Pages take no part in matching calls; a controller with one endpoint for programs counts as `rest` |
| Used systems over HTTP | Feign clients (`name`, `url`, `path`, operations), MicroProfile REST clients as before, classes calling `RestTemplate`, `WebClient`, `RestClient` or the Jakarta REST client | connection to the matching REST endpoints of another application; otherwise a partner system named after the address from the code (scheme, host, port), the configuration key (`${routing.url}`) or the client, with `target-unknown` under Open when no address is in the code |
| Message channels | `@JmsListener`, `@KafkaListener`, `@RabbitListener`, message driven beans, `@Incoming`; sending methods of the JMS, Kafka and RabbitMQ templates and producers, `@Outgoing`, SmallRye emitters | a channel between sender and receiver, with contract channel, target, distribution and message types ([events.md](events.md)); sender and receiver of the same named channel in two applications are connected (`channelRelations` in the export). A destination read from the configuration (`@ConfigProperty` or Spring `@Value` on a field or constructor parameter, a placeholder `${key}` in a listener) names the channel by its key; the report shows the key with its values per profile from `application.{properties,yaml,yml}` and `application-<profile>.*`, environment variables as such. A channel whose name is only known at run time is listed under Open (`channel-unnamed`) and connects nothing |
| Database | JPA entities, Spring Data and Panache repositories, MyBatis mappers (annotations or XML mappers among the resources), classes using the JDBC support of Spring (a field of `JdbcTemplate`, `NamedParameterJdbcTemplate` …, or a subclass of `JdbcDaoSupport`) | one database per application, labelled with the kinds of access; left out when the workspace declares a database (`kind: database`) related to the application. Not shown in the context map |

Names come from constants only: string constants and `static final` fields in the code, annotation values,
`@Resource(lookup)` of injected destinations, a base address given to a client builder, a configuration key injected
with `@Value` or `@ConfigProperty`; nothing is executed and no configuration file is read. When the sources lack a
type these recognitions depend on, the classes using it are listed under Open (`interface-unresolved`) instead of
being left out.
The same hint names an inbound adapter that extends or implements a missing type directly, e.g. a resource that
implements an interface generated from an OpenAPI description outside the class path: its endpoints sit on that
interface and cannot be recognised until its artifact is added to the class path. A class counts as inbound adapter in
the package `adapters.in.package` or when it carries an HTTP annotation or uses HTTP types of a technology, e.g.
`Response` of JAX-RS or `ResponseEntity` of Spring; other classes with a missing supertype are not named.

Declarations of the workspace keep precedence: a declared relationship replaces a connection found in the code
between the same participants.

### How clients are connected

dddlens reads HTTP method and path of every operation from Jakarta REST annotations (`@GET`, `@POST`, … and `@Path`
on type and method, packages `jakarta.ws.rs` and `javax.ws.rs`). An inbound adapter class with an own `@Path`
replaces the path of the interface it implements. A client operation matches an offered operation of another
application with the same method and path; names of path parameters (`{id}` and `{orderId}`) and slashes do not
matter, upper and lower case do.

- A client that matches interfaces of exactly one other application is connected with every interface it hits;
  operations without a match are findings (`unmatched-operation`).
- A client that matches interfaces of several applications is connected with the only one that offers all its
  operations; a note (`client-target-by-coverage`, DDDLENS-183) names the others and how many operations they offer.
- A client that matches none (`unmatched-client`), or several applications none or more than one of which offers all
  its operations (`ambiguous-client`), is a finding, not a guessed connection. So is a client without any HTTP annotation (`no-http-endpoints`).
- A client that only matches its own application is noted (`self-call`), not drawn.

The context map shows only known contexts: the open end of a client without target appears only in the component
diagram and as finding `unmatched-client`; to show it in the context map, name the target as external system with a
relation (`relations: [{ from: <application>, client: <client>, to: <external system> }]`).

If an application is reached under an additional prefix, e.g. behind a gateway, name it with `pathPrefix`.

### Specifications as contracts

Every OpenAPI description of the workspace becomes a contract of the system: those under `applications[].apis` and
`applications[].consumesApis`, those the frontends read (`frontends[].apis`) and those an `API` entry of the
software catalogue defines (`spec.definition` with `$openapi`, `$text`, `$yaml` or the description itself; an empty
definition gives none). Descriptions with the same file, in whatever spelling (a file the catalogue names counts
relative to the workspace), or else with the same title and the same `info.version` are one contract.

- **Providers** are the applications that name it under `apis` or, in the catalogue, under `providesApis`, and those a
  frontend names as the application of a description it reads. Only when none is named, the analysed application
  whose code carries out the most of its operations by method and path, at least half of them, is one; the same name
  of a method alone does not count, and an application with fewer of the same paths, e.g. a backend for frontend that
  passes some calls on, does not become a second provider. Several applications that each carry out all operations
  are all providers. Several that carry out the same largest part, but not all, stay providers, and the finding
  `provider-ambiguous` (DDDLENS-192, warning) names them; listing the description under `apis` of the application
  that offers it settles the case. An operation matches an endpoint by
  method and path: first with the base path of the server (`servers[0].url`), then without it, then with the
  `pathPrefix` of the application, last by its `operationId` and the name of the method. Several endpoints of one stage
  are the finding `contract-ambiguous` (DDDLENS-188), as is a method of a client that fits several operations; none
  is taken.
- **Users** are the clients whose relations reach its operations, the steps of processes whose performers call such a
  client, the frontends whose calls reach them, and the applications that name it under `consumesApis` (marked
  declared). Such an application without a relation is matched directly against the description, so that the
  description of a partner system needs no provider in the workspace.
- **Deviations** are findings: an operation the provider does not carry out (`contract-operation-without-endpoint`,
  DDDLENS-184, warning), an endpoint of a provider no description it provides contains
  (`endpoint-without-contract`, DDDLENS-185), a contract nobody uses (`contract-unused`, DDDLENS-186), a contract no
  analysed application provides (`contract-without-provider`, DDDLENS-187) and a named use without client
  (`consumed-contract-without-client`, DDDLENS-191, warning; not for an application whose analysis failed). The
  endpoints without description are listed once per application, with its first contract. A description only
  frontends read gives neither DDDLENS-184 nor DDDLENS-185: the frontend already reports its calls without endpoint,
  and such a description is no contract the backend states.

In source mode a client whose generated interface is missing takes its operations from the description whose tag
names that interface (`orders` for `OrdersApi`); the note `interface-unresolved` then names the description. dddlens
asks the descriptions in this order and stops at the first level that describes the interface:

1. those under `consumesApis` of the application in the workspace file,
2. those the component of the application in the catalogue names under `spec.consumesApis`,
3. all it knows: under `apis` and `consumesApis` of all applications, of the catalogue and of the frontends.

If several descriptions of that level describe the interface, it takes the one that describes the missing interfaces
of all clients of the application, as one run of a generator makes the interfaces of one description; otherwise the
finding `contract-ambiguous` names them and none is taken. Naming the description under `consumesApis` settles such a
case. A client whose generated interface is not missing, but lies outside the base package, e.g. in a library, takes
the HTTP operations of that interface.

### Declarations

```yaml
version: 1
system:                         # optional
  output: system                # default: system/ next to the workspace file
  language: en                  # de or en; default en
  strict: false                 # true: warnings of the system count as errors (exit code 1)
  formats: [nomnoml, plantuml, html, svg]   # optional, keys as under output in dddlens.yaml (docs/rendering.md)
  svg: { sources: [plantuml] }  # images of the component diagram and the context map
  page: { source: plantuml }    # system/diagrams.md, linked from the entry page
applications:
  - name: order-service
    analysis: com.example:order-service:1.4.0
  - name: payment-service
    analysis: com.example:payment-service:2.0.0
    pathPrefix: /payment        # optional: prefix in front of the offered paths
    classification: supporting  # optional: core, supporting or generic
externalSystems:
  - name: shop-frontend
    kind: frontend              # frontend, partner or database
    description: Web shop       # optional
  - name: bank
    kind: partner
    classification: generic     # optional
  - name: loyalty
    kind: partner
    status: planned             # optional: planned or active (default)
relations:
  - from: shop-frontend         # external system -> application
    to: order-service
    interface: OrdersApi        # optional; simple or qualified name
  - from: payment-service       # application -> external system: name the client
    client: BankRestClient
    to: bank
    kind: conformist            # optional
  - from: order-service         # fixes the target and kind of a derived connection
    client: PaymentRestClient
    to: payment-service
    kind: customer-supplier
    prefix: /pay                # optional; replaces pathPrefix of the target for this client
```

- A declaration for a client replaces its derived connection; if they differ, the report names the replaced one
  (`overridden-derivation`). Without `interface` a declared connection to an application leads to the interfaces the
  client matches there, or to the application as a whole.
- Unknown keys, names and kinds, a `client` from an external system or a missing `client` from an application are
  errors of the file with line and column (`DDDLENS-004`). A `client` or `interface` the code does not have stops the
  overview with `DDDLENS-007` after the applications are documented.
- Workspace files without these keys stay valid; the format version stays 1.
- `classification` (`core`, `supporting`, `generic`) of applications and external systems is shown in the context map
  (style of the box), the report and `system.json`. Declared parts of an application without own classification take
  the one of the application.
- `status: planned` marks an external system that does not exist yet. The context map draws it dashed and its
  connections pale; each connection to it is noted (`planned-system-connected`).
- `system` of an external system (and of a frontend under `frontends`) names the system it belongs to, as for
  applications ([Systems of the boxes](#systems-of-the-boxes)).
- `receives` and `sends` of an external system name the contract channels of AsyncAPI descriptions it reads from or
  writes to, with the `subscription` it reads through if it has one of its own; the system is then connected over the
  contract channel ([events.md](events.md#external-systems)).
- An application with several declared bounded contexts (`partitionKind: bounded-context` in its `dddlens.yaml`) is
  drawn as a frame with its bounded contexts, and its declared foreign concepts become `uses concepts` edges; an owner
  that is no system of the workspace is a warning (`foreign-concept-owner-unknown`). See
  [bounded-contexts.md](bounded-contexts.md).

### Systems of the boxes

Several applications often form one product system, e.g. a backend, its importer and its frontend. `system` at an
application, a frontend or an external system names that system; without it dddlens takes `spec.system` of the
component of the same name in the software catalogue. A value of the workspace file wins over the catalogue; where
they differ the finding `system-differs-from-catalog` (DDDLENS-189, info) says so.

- Each box still is a bounded context of its own. Its fill keeps showing its kind and classification; the **outline**
  takes the color of its system: in the context map, the component diagram, the web UI and `system.json`. A planned
  system keeps its dashed line in the color of its system.
- The colors come from a palette of eight, given to the systems in the order of their names. From the ninth system
  on the colors repeat; the finding `system-colors-repeated` (DDDLENS-190, info) names the systems sharing one.
- The legend of both diagrams, of the web UI and of the page of the overview names each system by the title of its
  `System` entry in the catalogue (else by its name) with its color and its origin (workspace or catalogue), and
  _without system_ if a box has none next to boxes with one. A workspace without any system looks as before.
- `system.json` lists the systems under `systems` (name, title, origin, color) and names the system of each
  participant and frontend under `system`; both keys are left out without systems.

```yaml
applications:
  - name: order-service
    analysis: com.example:order-service:1.4.0
    system: shop                # optional: the system the application belongs to
frontends:
  - name: shop-web
    directory: ../shop-web
    system: shop
externalSystems:
  - name: bank
    kind: partner
    system: billing
```

The example `dddlens-examples/system-groups` shows two systems, one taken from the catalogue, a deviation and
boxes without system.

### Kinds of relationships

Kinds follow strategic DDD: `partnership`, `shared-kernel`, `customer-supplier`, `conformist`,
`anticorruption-layer`, `open-host-service`, `published-language`. A declared `kind` applies to the pair `from` →
`to`. Without a declaration dddlens suggests a kind where the code shows signs of it:

| Suggestion | Sign |
|---|---|
| Conformist | a model of the used interface appears in a port the outbound adapter implements |
| Anticorruption Layer | no model of the used interface appears in those ports; the adapter translates |

Suggestions are marked as such in the context map, the report and the export. If the clients of one pair suggest
different kinds, the pair gets none and a finding (`conflicting-suggestions`). A pair without declared or suggested
kind is noted (`relation-without-kind`).

## Frontends

The section `frontends` names the frontends that call the applications: their project, the descriptions of the
interfaces they call and which application serves which prefix of their addresses. dddlens reads their sources and
puts them into the system overview with the connections their code proves; an external system of kind `frontend`
with the same name is replaced. See [frontends.md](frontends.md).

## Deliveries

The section `deployments` names where the definitions of deliveries and the charts lie. dddlens reads them from
Git, renders the charts with their values per environment on this computer and assigns every resource to an
application: tree of resources, configuration values per environment, reachability from outside, network and mesh
rules at the connections of the system overview, environment matrix and comparison of two environments. Nothing runs
against a cluster. A workspace without `deployments` loads nothing of it. See [operations.md](operations.md).

## Security

The build commands of a workspace file run without asking, with the rights of the user, through the system shell.
Read a workspace file from a source you do not control before running it, or run it with `--no-build`.

## Use cases across applications

In a run of the workspace the use case views ([use-case-views.md](use-case-views.md)) continue into the other
analysed applications through the relations of the system overview: REST operations to the use cases behind them,
named channels to their receivers. `system.useCaseDepth` (default 3, 0 for not at all) sets how deep.

A run of selected applications continues their views as well: it analyses the other applications without build, from
the classes as they are, and writes none of their outputs. An application that cannot be prepared that way is left
out, and nothing continues into it.

## Documentation pages

The section `documentation` of the workspace file writes the architecture page of every application and an overview
page of the system into a folder next to the workspace file, without touching handwritten files there. See
[documentation-pages.md](documentation-pages.md).
