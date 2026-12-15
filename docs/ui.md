# Web UI

The web UI shows a workspace in the browser. It starts at the system and goes down to an application, a part, a use
case, a type and its code, and sideways to tables, external systems, channels and interfaces that other applications
use. It reads the outputs of the last runs of the workspace (`model.json` of each application, `system.json` and
`dddlens-run.json`) and never changes them; what it shows is what the files show.

## Start

Build dddlens with the profile `ui`; it downloads Node itself and puts the user interface into the jar:

```bash
mvn -Pui clean install -DskipTests
```

Start the web UI with the start artifact in the folder with the workspace file (from a release: `java -jar
dddlens-<version>.jar ui …`; the first start loads the web UI through Maven):

```bash
java -jar <dddlens>/dddlens-launcher/target/dddlens-0.4.0.jar ui dddlens-workspace.yaml
```

| Option | Meaning |
|---|---|
| `<workspace file>` | workspace to open; without it the start page asks for one |
| `--port <n>` | port, default `8686` |
| `--host <address>` | address to listen on, default `127.0.0.1`; any other address prints a warning |
| `--no-browser` | do not open the browser |
| `--run[=<application>,…]` | run the workspace (without builds) before opening it, all or the named applications |
| `--run-only[=<application>,…]` | only run, without starting the server; reports each failed application and the system overview with the same lines as the command line, and ends like the command line: with exit code 1 if an application failed, the system overview could not be written (the one of an earlier run then stays) or the written overview has error findings, otherwise with 0 |

An application without outputs is shown as *never run*, one whose last run failed as *run failed* with the stage and
the message of the failure; both can be opened, their parts stay empty.

The blue button *Change workspace …* beside the name of the open workspace in the header leads to the start page again: recently opened
workspaces, the path of a workspace file and the wizard. The open workspace stays open until another one is opened.

*Browse …* beside a path, on the start page and in the wizard, opens the dialog of the operating system on the
computer of the server and takes over the chosen folder or YAML file; a browser itself cannot tell paths. On Windows
the dialog comes from PowerShell, on macOS from `osascript`, on Linux from `zenity` or `kdialog`. Without a screen
at the server, e.g. in WSL, a container or on another computer, the button is missing and the path is typed.

Without a project of your own, try the example workspace
[dddlens-examples/ui-workspace](../dddlens-examples/ui-workspace/dddlens-workspace.yaml) with `--run`: five
applications that call each other, one of them from sources, one that fails.

## Views

| View | Address | Shows |
|---|---|---|
| Start | `#/` | open a workspace, recently opened; `#/?change=1` with an open workspace to change it |
| System | `#/system` | the system drawn: callers, applications and external systems with arrows from the user to the used one, labelled with the kind of relation between the contexts (`?` suggested by dddlens, dashed for using concepts only), and arrows from sender to receiver over channels, labelled with the contract channel; the component diagram and the context map of the last run in tabs; applications with version, revision, last run and figures; external callers and called systems; relations, with the description of interfaces they use. With systems of the boxes ([workspace.md](workspace.md#systems-of-the-boxes)) the outline of each box takes the color of its system and a legend names the systems with title and origin. The context map shows only known contexts; the open end of a client without target appears only in the component diagram and as finding `unmatched-client`, until the workspace names the target as external system with a relation ([workspace.md](workspace.md#how-clients-are-connected)) |
| Application | `#/app/<name>` | first the aggregates, drawn (one frame per aggregate with its root and members, dashed arrows to other aggregates it refers to) and listed with the use cases writing and reading them, repository, part and members; then parts, modules, use cases with their callers, interfaces, tables, findings, files |
| Types | `#/app/<name>/types` | all types; filters by name, role, source of the role, layer, part and *without role* stay in the address |
| Part | `#/app/<name>/part/<part>` | aggregates with their members, use cases and lines between them; parts it uses and that use it |
| Use case | `#/app/<name>/usecase/<entry>` | the way through the layers from the callers to the targets, with lines for who calls whom (dashed: through an interface with several implementations); the calls with calling method and line, *Code* opens the lines around the call with *Open in IDE*; open ends; continuations in other applications |
| Type | `#/app/<name>/type/<class>` | roles with their source, part, use cases, relations, findings and the code, read only; for a port the diagram of the adapter or group implementing it |
| Interface | `#/app/<name>/interface/<class>` | operations and the use cases they start, callers or the called application; for an offered interface the diagrams of the controllers implementing it |
| Target | `#/reach/<table\|channel\|external>/<name>` | every use case that reaches it, also through a use case of another application |
| Frontend | `#/frontend/<name>` | a frontend read from its sources ([frontends.md](frontends.md)): its routes as a tree with the calls each reaches and the findings at them, the descriptions of interfaces per application, the operations it uses with endpoint and the use case they start, packages whose code is missing, the findings of the match; *Prefixes · Fix …* sets, changes or removes which application serves a prefix of its addresses in the workspace file, effective with the next full run |
| Route | `#/frontend/<name>/route/<path>` | the components the route shows (external ones marked), the services and stores whose calls it reaches, these calls with their place in the code and the operations, endpoints and use cases they lead to, the findings at them; the diagram of the route |
| Specification | `#/specification/<description>` | a description of interfaces as contract of the system: its operations, the providers with the stage each operation was matched in, the users (clients, steps of processes, frontends, and the applications that name it under `consumesApis`, marked *declared*) and the deviations; linked from interfaces, relations and the catalogue card |
| Operation | `#/operation/<description>#<operation>` | an operation of a description of interfaces: endpoint and use case, the calls of the frontends using it and the routes that reach them |
| Contract channels | `#/contract-channels` | the channels of the AsyncAPI descriptions of the workspace with address, senders and receivers ([events.md](events.md)) |
| Contract channel | `#/contract-channel/<description>#<channel>` | description, address, messages and operations; the drawing of the channel, the same as its diagram (use cases over the tables of the handover paths, senders and receivers with their adapters, distribution and queues), each box leading to its page, and the diagram files; senders and receivers with their channel in the code, distribution or subscription and the basis of the assignment; handover paths with their triggers; findings. _Fix …_ declares that an external system of the workspace receives from or sends to the channel, with the queue it reads through |
| Channels | `#/app/<name>/channels` | the message channels of an application with key, values per profile, message types and contract channel; _Assign_ writes the assignment of a channel to a contract channel into the workspace file |
| Processes | `#/app/<name>/processes` | the BPMN processes of an application with versions, deployment and the state of their steps; open performers with a proposal for `processes.workers` ([processes.md](processes.md)) |
| Process | `#/app/<name>/process/<key>` | the model in a viewer with its versions, markers for steps without code, a click on a step opens its page; steps, messages (*Assign a channel …* writes `processes.messages`), errors, variables and findings |
| Step | `#/app/<name>/process/<key>/step/<element>` | work type, performers with their code and per performer the chain into use cases, ports, adapters and their ends |
| Process map | `#/processes` | the processes of all applications in a column per application with performers, called applications, started processes and messages; also a section of the system view, listed under *System views* |
| Files | `#/app/<name>/files` | configuration (`dddlens.yaml`), workspace file and the JSON outputs of the last run, e.g. the model export, read only; `?file=<name>` (`export` for the model export) and `&find=<text>` lead to a place |
| Operations | `#/deployment` | the environment matrix: per application and environment chart with version, images, state of rendering, number of resources and findings; a cell that differs from the environment before is marked; the definitions of deliveries with a link to their source, the software catalogue and the findings about deliveries ([operations.md](operations.md)). _Fix …_ at a workload of no or of several applications names its image or chart under `applications[].deployment` of the chosen application in the workspace file, effective with the next full run. The side bar shows the entry under *System views* only when the workspace names deliveries |
| Resources of an application | `#/deployment/<environment>/<application>` | switch of the environment on top, then the tabs *Resources*, *Properties per environment* (`…/properties`) and *Reachability* (`…/reachability`); the tab stays when the environment changes. *Resources* draws the sources (definition, chart, values in the order Helm applies them) and per namespace a frame with one row per group, one card per resource with its icon, its key facts and its findings; a click on a card shows its meaning, the facts, the template with line and labels, and _Show code_ the file of the template, chart, values or definition from the copy the run fetched, at its line, read-only with _Open in IDE_ and a link to the page of the file on its Git host |

Every address can be kept as a bookmark; Back and Forward of the browser go through the views. After a step sideways
(e.g. from a use case to the application it calls) the way shows *← back to* the view you came from.

`Ctrl K` (`⌘ K`) searches every kind of element by name: applications, use cases, types, interfaces, parts, tables,
channels found in the code, external systems, frontends with their routes, components and services, descriptions of
interfaces with their operations (also those of the contracts), the relations of the system by client and called
application, contract channels with their messages and operations, and with deliveries their
environments, definitions, charts, values files, resources, the processes in the environments they are delivered in and the entries of the software catalogue. The hits are grouped by
kind under a heading of their own, at most five each; a message or operation of a contract leads to its channel. Every hit has a second line: a type, use case or interface its role, a part its
classification, an application the number of its use cases, a table, channel or external system the number of use
cases reaching it, a message or operation of a contract its channel, and the application it belongs to. Where more types match, *show N types in …* opens the list of
types of that application filtered by the query; for the other kinds *and N more · show all* opens the page of all hits
(`#/search?q=…`) at that kind. The type view of an adapter shows its adapter diagram, for a group of outbound adapters
the diagram of the group.

*Files* shows the YAML files with highlighted keys and comments, folding every key or list item with indented lines
below it, and a JSON file as a tree that opens node by node, with a search over keys and values whose hits open the tree
up to them; *Expand all* and *Collapse all* work on both. Only the listed files can be read. *Show in the
model export* on a type, use case, interface or part opens the model export at its entry, *Model export* on the page
of an application the export itself. *In the file* opens the configuration at a rule, single assignment or part: on
*Rules and parts* for each of them, on a type for the rule or single assignment its role comes from, on a part for its
declaration (address `?file=configuration&at=rule:<id>`, `class:<class>` or `part:<name>`). The YAML has a search
like the JSON whose hits open the blocks around them. The reports of the last run (`report.md` and the other Markdown
outputs) are listed too, shown formatted, with a search over their blocks and the rows of their tables; *Open report*
beside a failed run leads to its errors.

*Settings* has a section *This computer* for what applies to all workspaces on it, kept in `~/.dddlens/settings.yaml`
and named there: the Graphviz program `dot` that lays out large diagrams ([rendering.md](rendering.md)), with
*Browse …*; empty, dddlens looks for it on the path and at the usual places and shows the one it found. Likewise the
program of the development environment chosen for *Open in IDE*: IntelliJ IDEA (`idea64.exe`, `idea.cmd`, `idea`,
also in the scripts of the JetBrains Toolbox) or VS Code (`code.cmd`, `code`). The section also names the log of the
server and links to it. A dialog of the system ends by itself when the server is gone or after 15 minutes.

*This computer: central folder*, also without an open workspace, shows the central folder of dddlens and where it
comes from (see below), the size of its caches with *Clear cache*, and the local Maven repository the renderers and
dependencies are resolved into; empty, it is the one of Maven (`~/.m2/repository` or the Maven settings), otherwise it
is used from then on. A central folder set here applies from the next start. *Set up start scripts* writes `dddlens`
(shell script and `.cmd`) for the running start artifact into `bin/` of the central folder: `dddlens <command>` starts
the command line, `dddlens ui` the web UI. The scripts `dddlens-ui` and `dddlens-ui.cmd` of versions up to 0.3.0 are
removed and named when dddlens wrote them; files of the same name that dddlens did not write stay. dddlens never
changes the `PATH` itself and shows the line that adds the folder, or that it is there already. The command line does
the same with `dddlens install`.

### Central folder (DDDLENS_HOME)

Everything dddlens keeps on a computer lies in one folder, `~/.dddlens` unless the system property `dddlens.home`,
the environment variable `DDDLENS_HOME` or the setting above names another (in this order):

| Below the folder | Holds |
|---|---|
| `settings.yaml` | the settings of *This computer* |
| `logs/` | the log of the server |
| `bin/` | the start scripts of *Set up start scripts* or `dddlens install` |
| `cache/bpmn` | rendered images of processes ([rendering.md](rendering.md)) |
| `cache/native`, `cache/graaljs` | native libraries of Helm and the resources of GraalJS, unpacked once instead of into the folder for temporary files on every start |
| `cache/helm` | charts Helm fetched for dependencies (`HELM_CACHE_HOME`, unless set) |

At its start dddlens removes what processes of it that ended abruptly left in the folder for temporary files
(`dddlens-*`, e.g. compiled sources, jobs of the renderers, charts): older than 12 hours in a folder other programs share,
all of them when the folder for temporary files lies below the central folder, as in the container; each run removes
its own anyway.
The container image sets `DDDLENS_HOME=/var/lib/dddlens` as a volume and points the local Maven repository
(`/var/lib/dddlens/m2`), the temporary files (`/var/lib/dddlens/tmp`) and `XDG_CACHE_HOME` there; the chart puts the
folder on its volume (value `home.path`, [kubernetes.md](kubernetes.md)), so a new pod finds renderers, charts and
caches again and nothing grows in the file system of the container.

The server writes its log to `~/.dddlens/logs/server.log`: its start with version and address, the workspace opened,
start and end of each full run with its options and times, the outcome of each application, and failed requests with
their stack trace; warnings and errors also go to the terminal. From 5 MB on the log becomes `server.log.1` and the
older ones move on; three of them stay. The page *Server log* (`/log`) shows its last 2,000 lines with a search that
keeps the matching lines and the stack traces below them; it is linked in the settings and beside every failed
application of a full run.

Where the page does something the command line does too (comparing states of the code, a full run, clearing copies,
comparing two recorded states, the analysis) it shows the same command under *As command* to copy, e.g. for a CI or a
script; the page does not run it.

*Also as a file* lists the pages and images of the last full run that belong to the view. *Open in IDE* asks the
server to open the source of a type in IntelliJ IDEA or VS Code at the line of its declaration
(`idea64 --line 12 <file>`, `code --goto <file>:12`); without a program found the view says so and leads to *This
computer*. Which of the two is chosen under *Settings*, where language (German, English) and appearance (light, dark,
as the system) are chosen too. These choices stay in the browser.

## Fixing findings

*Fix …* on a type (and on an open end at a type without role) opens a panel with the ways to correct its assignment:
adopt the proposal of the analysis, assign a role (with identity field or aggregate where the role needs one, chosen
from the valid values), only put it into a part, exclude it or remove its single assignment. Every way shows the change
of the `dddlens.yaml` of the application before it is saved, with three lines around it; everything else in the file
stays byte for byte, comments and line endings included.

- Roles from the code (DomainLifeCycles markers, jMolecules) cannot be changed; the panel names them.
- A role the conventions give the type already (the rules of the profile) needs no entry; the panel says so instead
  of writing one ([configuration.md](configuration.md#conventions)).
- An input the run would reject is rejected before saving, e.g. an aggregate without identity field or a repository
  without an existing aggregate; nothing is written.
- A file changed outside since the panel read it is not overwritten; *Reload* shows the change on the current state.
- After saving, the application runs again quickly: without build, images, sequence diagrams and documentation pages,
  into a folder for temporary files. The views show this state at once, marked *quick run*; the outputs of the full
  run in the workspace stay as they are until the next full run. A failed quick run keeps the correction saved and can
  be started again from the status line.

*Fix …* at a table of a use case sets whether the use case reads it, writes it or does not use it
([use-case-views.md](use-case-views.md)). The panel lists the methods of ports through which the use case reaches the
table, each with the access derived from the names and the one set in the configuration; it follows the use case on
the types read once per application, so the first opening may take a few seconds. The choice is written for the whole
method if it reaches only this table, otherwise as an exception for this table; an existing setting is changed, not
doubled. *Remove the setting* goes back to the derived access. Preview, saving and the quick run work as for types; the
view then marks the table as *set*.

*Proposals of the analysis* runs the analysis ([analysis.md](analysis.md)) without build and lists the types where it
deviates from the configuration, with signs and confidence. *Adopt …* opens the panel with the proposal chosen; the
new entry gets the comment `# adopted from analysis`. *ignore* hides a proposal in this browser window. *Adopt rule …*
opens a proposed rule in the panel for rules.

## Rules and parts

*Rules and parts* lists the pattern rules with the number of types that get their role from each rule and the number
it matches; a rule without hits and a rule that code, class entries or rules with higher priority hide everywhere are
marked. Adding, changing or removing a rule, and adding, renaming or changing a part, goes through a panel whose
preview is built with the role resolution of a run: the types it matches, the types whose role or part changes and
the types where it does not take effect, with the reason (role from the code, class entry, other rule). A new rule
stands before the first rule with lower priority. Renaming a part renames it in the relations between parts too; a
part a relation names cannot be removed. Saving follows the same rules as a correction: only the entry changes, a file
changed outside is not overwritten, and the application runs again quickly.

The tab *Effective* shows what holds in a run besides the file ([configuration.md](configuration.md#conventions)):
the profile and whether the file names it or it was recognised, every convention with its switch, the number of types
or entries it decided and examples, the entries the conventions add, and the entries of the file a convention covers.
*Remove …* at a covered rule opens the panel to remove the rule, at a covered single assignment the panel *Fix …*
with *Remove the single assignment* chosen; both show the line that goes. The view of a type names on what its part
rests: named as class, through the aggregate, the Maven module or the package, or derived from the types it uses.

The rules need the types of the application read as in a run. After a workspace is opened, the UI reads them for all
applications one after the other in the background; the first opening of an application not read yet reads it at
once, without waiting for the others, and says so. The model built for the file is kept: opening the rules again,
the tab *Effective* and the preview of a change take it. After a run the types are read anew, unless the run took the
same compiled sources (below).

Sources compiled by dddlens ([sources.md](sources.md)) are kept while the UI runs: a run from the UI, a quick run and
the rules compile the sources of an application once and again only after sources, resources, POMs, class path or
compiler settings changed. Each process keeps its own; the folders go when the UI ends.

When the Maven modules are cut by subject ([modules.md](modules.md)), *Proposal from the modules* lists one part per
module or aggregating module that holds a subject and a shared kernel per module the subjects share, each with its
modules, the number of its types and the reason; parts already declared with these modules are left out. *Adopt …*
opens the panel for a new part with the name and the modules of the proposal; the name can be changed there, and
the preview shows the new entry with `modules: […]`.

## Full runs and recording

*Full run …* in the navigation runs the chosen applications, as `dddlens run` does, and shows each application step by
step (build, resolution, analysis, output) with the last line of the build. It shows how long the run, each
application and each step take, counting on while they run. Where a step goes through a known number of items it
shows the count and the item: the source files compiled in the resolution of a run from the sources, the classes read
in the analysis and the images rendered in the output (`Images 40/185 · Order`), the last two with a bar. Applications not chosen whose outputs a
run of only some of them reads for the calls between applications are listed as well, while they are read. One full
run at a time; a second is rejected while one is going on. *Cancel* stops it, also during the build; nothing is
recorded then. While the commit after the run is made (with the hooks of the repository, which may take a while),
the panel says so instead of offering *Cancel*. A run whose system overview could not be written counts as failed and
names the code and message of the cause; the system view then marks the overview of the earlier run as outdated.

The way of the run is chosen in the panel ([sources.md](sources.md)):

| Way | Like | Reads |
|---|---|---|
| *with build* (default) | `dddlens run` | the classes after the build command; `source` of the workspace file applies |
| *without build (take the classes as they are)* | `dddlens run --no-build --source classes` | only compiled classes; an application without them fails, the sources are not read |
| *from the sources (without build)* | `dddlens run --source sources` | the sources of the project folders, compiled by dddlens; generated types are missing |

*Render images* (on by default) can be switched off for a quicker run: diagram texts, report, export and pages are
written anew, no image is rendered, and the images of the last run with images stay as they are and are shown where
they exist; the run says so.

*Current state of the project folders* passes over fixed states of the workspace file ([workspace.md](workspace.md)),
like `dddlens run --current`. After the run each application shows *from classes* or *from the sources*, so that a fallback to the sources, e.g.
with `source: auto` and missing classes, is seen at once; the command line names it in the line of the application
(`... files -> out/ from sources`).

With *Record the state as a commit afterwards* a successful run that changed files becomes exactly one commit in the
repository of the workspace. It holds only the files of the workspace: the workspace file, the output folders of the
applications, the system overview of a run of all applications, the entry page and `dddlens-run.json`, and the
configurations that lie in that repository. Other changed or staged files stay as they are; hooks and signature of
the user apply; nothing is pushed. No commit is made after a failed run, without changes, without a repository or
author, or while a merge or rebase is in progress; the panel says why. The message is `dddlens: <application> @
<state>` (several applications comma separated; for all of them the name of the workspace with one line per
application), after an optional text of the user. *Record state* records later, e.g. after a run without recording.

The settings of the workspace (record runs, quick run after a correction, template of the commit message) are under
*Settings* and are written into the section `ui` of the workspace file ([workspace.md](workspace.md)); runs from the
command line ignore it. A workspace with deliveries also shows whether runs fetch missing dependency charts; this
switch is `deployments.buildDependencies` and holds for runs from the command line too ([operations.md](operations.md)).

*Open changes* of an application shows the difference of its `dddlens.yaml` to the last commit of the repository it
lies in, e.g. after corrections, with a full run to take them over or *Discard* to restore the committed file.

## History and comparison

*History* (for the whole workspace in the navigation, for an application on its page) lists every commit of the
repository of the workspace that changed a model export, whoever made it, newest first and page by page: time, author,
message, state of the documented project (its commit, or its version) and key figures: types, types without role,
findings by severity, aggregates and the size of the largest, ports (also repositories and outbound services),
adapters, use cases and interfaces. Uncommitted outputs appear on top as *not recorded*. A chart shows the development
of one key figure; the table holds every value. A state whose model export cannot be read, e.g. in a format of
another version, appears without key figures and cannot be compared. Without a repository, when Git ignores the output
folders or before the first commit a note says why there is no history; everything else works as before.

Ticking two states and *Compare* opens the comparison in the usual views: the address carries
`?compare=<older>..<newer>` and keeps it while navigating until *End comparison*. The views show the newer state and
mark what is new, removed or changed: applications and their interface relations, types with their roles and
relations, parts, use cases with the types they use and the tables and systems they reach, interfaces with their
operations, tables. The differences follow the logic of `dddlens diff`, extended by parts, use cases and interfaces. The
list of differences beside the view leads to every marked element; an element that only exists in the older state
opens in that state and is marked as removed.

*Compare states …* on the page of an application compares two states of its **code** instead of two recorded states:
a branch, tag or commit of its project directory each, e.g. a feature branch against `main`, and the way (from the
sources by default; with build or the classes as they are under *More options*). A click into a field lists the last
commits on the checked out branch, the branches (those only on the remote marked) and the tags with date and message,
for a merge the first line of its description; typing filters them by name, commit and message. Any expression of git
can be typed, e.g. `HEAD~3`; below the field stands the commit it names or why it names none. The newer state left
empty is what the project directory has checked out, named in the field. While it runs, the page lists the steps of
each state as a full run does (fetch copy, build or compile, resolution, analysis; a state documented before is taken
over), then the comparison of both, with the time since the start and the last lines of a build. Leaving the page does
not stop it: coming back shows the comparison going on, or the last one, and *Open comparison*; a second comparison is
refused until the first ends. Both are documented in copies of their own, as `dddlens diff --code` does
([diff.md](diff.md)); the page shows the progress and then opens the application in the comparison mode with the
states `code:<application>:<commit>`. The changes of the code beside the comparison list the commits and files between
both commits, as for recorded states. A state from before the configuration existed is documented with today's one
([diff.md](diff.md)). *Settings* shows the folder of the copies (`checkouts` of the workspace file, else `.dddlens/repositories`), lets
it be changed, also with *Browse …*, which writes `checkouts` into the workspace file, and lists the copies with size
and last use and removes those no fixed state points to, or after a question all of them; a fixed state is then
fetched and built again by the next run. Copies already made stay in the old folder when it changes.

## Interface

The browser talks to the server through a REST interface described in
[dddlens-ui/src/main/openapi/dddlens-ui-api.yaml](../dddlens-ui/src/main/openapi/dddlens-ui-api.yaml): queries under
`/api/query/…`, commands under `/api/command/…`, files of the workspace under `/api/files/…` and events under
`/api/events`. Errors are `application/problem+json` with a dddlens error code. Commands need the key of the start
(`/api/session`, header `X-Dddlens-Key`) and a request from the own origin; files are served only from inside the
folder of the workspace and only as pages, images, diagram sources and JSON.

## Development

The user interface lives in `dddlens-ui/src/main/web-app` (Angular, Angular CDK, ELK.js for the layout of parts).
With Node on the path (`dddlens-ui/target/node` after a build with `-Pui`):

```bash
npm start         # dev server at http://localhost:4200/ with live reload; /api goes to a jar running at port 8686
npm run build     # into dddlens-ui/target/classes/web
npm run test:ci   # component tests
npm run lint
npm run e2e       # probes with Playwright against the example workspace; needs the jar built before
```

`mvn -Pui,ui-e2e verify -pl dddlens-ui` runs the probes in the build, including the accessibility check (WCAG 2.1 AA,
light and dark) of every view.
