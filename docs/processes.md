# Business processes

dddlens shows the BPMN 2.0 processes of an application next to its architecture: which steps a process has, which
code performs each step, which models are deployed, and where model and code do not fit together. dddlens reads the
models and the code; it never runs them and needs no engine.

## Where the models come from

| Source | How |
|---|---|
| The application | `*.bpmn` and `*.bpmn20.xml` among its classes and resources, also inside its archives |
| Further sources | `applications[].processes` in the workspace file |

```yaml
# dddlens-workspace.yaml
applications:
  - name: order-flows
    directory: ../order-flows
    processes:
      - ../order-models                                   # file or folder, searched at any depth
      - repository: { url: "https://git.example.org/order-models", tag: v3 }
        directory: models                                 # folder in the copy, optional
      - artifact: com.example:order-models:1.2.0          # archive with models among its entries
```

Models of further sources are versions of the processes of the application. Without a deployment in the code they
are not deployed.

A participant of a collaboration whose process is empty and not executable, a pool drawn as a black box, is a partner
outside the model like a participant without process; its empty process is not listed.

## Versions and deployment

Models with the same process identifier, or else with the same name (ignoring case, blanks and special characters),
describe one process. The deployed version leads; the others stand next to it with the steps only they have. A model
belongs to the application that deploys it. dddlens recognises deployments in the code (see below) and by patterns of
the configuration. An application without any deployment in its code counts its own models as deployed when it
checks its performers. A deployment whose resource the code knows only at run time, e.g. a name handed in through a
port, deploys the models of the application itself, unless another deployment names them.

## Who performs a step

A step names a work type (in Zeebe the job type). A performer is a class, and its method, that the code registers for
a work type. dddlens binds each step to the performers of its work type, across all applications of the workspace.
Companions of a step, e.g. task listeners, bind the same way. Elements the code names by identifier bind directly.

The technology `java-zeebe` reads, for the Java client and the Spring SDK of Camunda 8:

| In the code | Becomes |
|---|---|
| `@JobWorker(type = …)`, without `type` the name of the method | performer |
| `newWorker().jobType(x)`; `x` a text, a constant, a placeholder `${key}` of the configuration, or the result of a method without parameters, then once per implementation; a parameter of a helper method of the same class takes the arguments of its calls | performer |
| `@Deployment(resources = …)`, `addResourceFromClasspath`, `addResourceBytes`, `addResourceStream`, `addResourceFile`, `addProcessModel` | deployment |
| `messageName(x)` | sent message |
| `bpmnProcessId(x)` | started process |
| `errorCode(x)` | thrown error |
| `variables(Map.of(…))`, `variable(name, value)` | set variables |
| `elementId(x)` | named element |

Performers are inbound adapters; their calls are followed like those of listeners. A performer implementing a use
case is that use case. The detail diagram of an inbound adapter shows the steps it performs as boxes leading to it,
and the step table of the architecture page names the use case each performer leads to.

A registration through a helper outside the analysed code, e.g. a small library wrapping the client, is recognised
by its arguments: a call handing over a `JobHandler` makes its text argument the work type. Where no value is known
until run time, the registration stays an *open performer*, listed in the report and the web app with file, line
and why; a pattern in `processes.workers` binds it (the web app offers one to copy). `analyze` appends the same
proposal as a comment to the configuration it writes, together with a hint where models from other repositories go.

In the web app a click on a step in the drawing opens the page of the step: its work type, its performers with their
code, and per performer the chain into the use cases, the ports they reach, the adapters behind them and the
tables, systems and channels at the end, each one click away. Type and use case pages name the steps they perform.

## Messages, errors and variables

Beyond its steps a process meets the code through messages, errors and variables. The report, the architecture page
and the process page list them per process:

| What | Connected to |
|---|---|
| a message an event or task names | the code publishing or correlating it by name; the channel it goes through |
| an error an event names | the code throwing its code (`newThrowErrorCommand(…).errorCode(x)`) |
| a variable a condition or mapping reads or writes | the elements and the code (`variables(…)`) writing it |

A message goes through a channel of the application, or a channel of a contract, when the names agree apart from
case and special characters. Otherwise `processes.messages` assigns it; the process page offers *Assign a channel …*,
which writes the entry into the configuration of the application. Messages a pool outside the model sends need no
sender in the code. Timers stay as text at their step.

## Patterns of a project

Projects that register workers their own way describe it in `dddlens.yaml`, without code:

```yaml
processes:
  enabled: true                                   # false reads no models
  workers:
    - implementing: com.example.flow.TaskHandler  # implementations of this type perform
      key: name                                   # method without parameters, returns the key
      workType: "flows.handlers.{key}.type"       # configuration key of the work type
      method: handle                              # optional
    - workType: "flows.shortcuts.*.type"          # every value is a work type
      registeredBy: com.example.flow.HandlerSetup # required without implementing
      kind: step                                  # step (default) | companion | jump
  deployments:
    - configuration: "flows.models.*.file"
      kind: resource                              # resource (default) | processId
  messages:
    - message: DocumentReceived
      channel: documents                          # or contract: <contract channel>
```

`*` stands for exactly one segment of a key, `{key}` exactly once in `workType`. Values come from the configuration
files of the application, of all profiles.

## Pictures

With `svg` among the formats (the default) every model becomes an image as its modeller drew it, rendered by bpmn-js
in the renderer `dddlens-renderer-bpmn` (see [rendering](rendering.md#processes)); the bpmn.io logo stays in each
image, as the licence of bpmn-js asks. The images are cached in `cache/bpmn` of the central folder (`~/.dddlens` or
`DDDLENS_HOME`, see [ui.md](ui.md#central-folder-dddlens_home)); `--no-cache` renders them again.
In the web app the same drawing opens in a viewer with the versions to switch between, markers for steps without
code, and every step leading to its page. A model without a drawing of its own (no BPMNDI, e.g. written by hand or
generated in code) gets no image; its page says so and lists the elements, each leading to its page as well.

## Process map

The system overview shows the processes of all applications in one picture, `system/system-process-map`, and in the
section *Process map* of its page: a column per application with its processes (dashed: not deployed), the
applications performing their steps, the applications and systems the performers reach, the processes a call activity
starts and the processes a message reaches, thrown by the model or published by the code of a performer. The web app
shows the map under *System views*; `system.json` carries it as `processLinks` (see [model export](model-export.md)).

A performer reaches an application over an interface its code calls, directly or through the ports, adapters and
clients it depends on, and over a channel its code sends on that the other application receives from. Both count the
same and look the same everywhere; the step chain of a step ends at the clients and at the channels its performer
sends on.

Per step, the page of a process names the systems the code of its performer calls: "Calls: ledger (BookingsApi)" for
an interface of another application or a partner system, reached over the ports, adapters and clients of the
performer, or the channel it sends on; with the client that calls, the application page of the system and the
sequence diagram of the use case. The web app shows the same at the selected element, in the list of steps, on the
step page and as a note at the element in the drawing; the search names the systems next to the step. On the process
map, an edge leads from the process to each system its steps call. `system.json` carries them as
`processLinks[].stepCalls`.

Where the workspace describes deliveries (see [operations view](operations.md)), a deployed process names the
environments its application is delivered to, with delivery, chart, release and namespace: on its page, on the process
map and in `system.json` (`processLinks[].deliveries`). Each environment leads to the tree of resources of the
application there. The pages written with the system overview carry this; `model.json` of an application does not, as
it is written before the deliveries are known.

A call activity may start a process another application of the workspace holds. A run of the whole workspace binds
the processes of all applications against each other: such a call raises no finding, and the call activity leads to
the process there on the process page, in the viewer, on the page of the element and on the process map.
`DDDLENS-143` remains for a called process found nowhere in the workspace. A run of single applications binds each on
its own.

## Into the sources

Every output points from a process to the places it comes from, the same way the links to classes do:

| From | To |
|---|---|
| an element (step, gateway, event, call activity) | the line of its start tag in the `.bpmn` file |
| a performer | its class at the first line of the method (`@JobWorker` or the registration) |
| a work type named by a constant | the class declaring the constant |
| a message or an error | the class sending, receiving or throwing it, if only one does |

Static pages link to the web view of the Git host at the analysed commit; without a known host the place stays text
(see [documentation pages](documentation-pages.md#links-into-the-sources)). A model found among the classes dddlens
compiled from the sources (`source: sources`) names its file among the resources of the project. In the web app the element panel shows the lines of the model around
the element and the source of each performer at its method.

## Findings

| Code | Meaning |
|---|---|
| `DDDLENS-140` | a step has a work type no code performs |
| `DDDLENS-141` | a performer has a work type no deployed model names; the hint names versions that do |
| `DDDLENS-142` | a work type is known only at run time |
| `DDDLENS-143` | a call activity calls a process found nowhere in the workspace |
| `DDDLENS-144` | a process waits for a message no code sends; messages from pools without process need none |
| `DDDLENS-145` | a process declares an error no code throws |
| `DDDLENS-146` | code throws an error code no model declares |
| `DDDLENS-147` | code names an element no deployed model has |
| `DDDLENS-148` | a process reads a variable neither code nor model sets |
| `DDDLENS-149` | a model leaves something open, e.g. an empty job type |
| `DDDLENS-150` | a process is deployed by no analysed application |
| `DDDLENS-151` | a model cannot be read; documents with a document type are rejected |
| `DDDLENS-152` | a pattern of `processes` matches nothing |

## Engines

The reader knows BPMN 2.0 only. What an engine adds comes from a dialect, an extension of the kind `PROCESS_MODEL`
(see [extensions](extensions.md)). dddlens ships `process-zeebe` for Camunda 8.
