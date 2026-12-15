# Frontends: from the page to the table

A workspace can name the frontends that call its applications. dddlens reads their sources – never builds or runs
them – and follows each route of a frontend through its components and services to the calls of interfaces, matches
those calls with the operations of the specifications of the interfaces, and the operations with the endpoints of
the analysed applications. The system overview then shows the frontend as an application with the connections the
code proves, instead of a declared external system.

The language extension **TypeScript** reads frontends; its technologies are **Angular**, **NgRx Store** and **NgRx
SignalStore**. Descriptions of interfaces are read by the extension **OpenAPI**. Both are extension points of the
SPI (see [extensions.md](extensions.md)), so further languages and formats can follow.

## Workspace

```yaml
frontends:
  - name: shop-web
    directory: ../shop-web                         # the project of the frontend, relative to the workspace file
    apis:                                          # descriptions of the interfaces it calls
      - ../order-service/api/orders-api.yaml       # a file
      - artifact: com.example:orders-api:1.4.0     # a jar with META-INF/openapi.yaml
      - url: https://example.com/payments.yaml     # an address
    prefixes:                                      # which application serves which prefix of the addresses
      - { prefix: /api/orders, application: order-service, rewrite: "" }
      - { prefix: /api/payments, application: payment-service }
    httpWrappers:                                  # optional: own classes that wrap HTTP requests
      - { class: Gateway, method: send, verb: DELETE, url: 1 }
    system: shop                                   # optional: the system the frontend belongs to
```

- `system`: the system the frontend belongs to; its box takes the color of that system in the overview
  ([workspace.md](workspace.md#systems-of-the-boxes)). Without it dddlens takes `spec.system` of the component of the
  same name in the software catalogue.
- The descriptions under `apis` are contracts of the system as well ([workspace.md](workspace.md#specifications-as-contracts)):
  the frontend is one of their users, with the operations its calls reach. A description with the same file or title as
  one of an application is the same contract; its page in the web UI and the section „Interface specifications“ of
  the system page show providers, users and deviations.

- `prefixes`: `rewrite` is what the prefix becomes on the way to the backend, like `pathRewrite` of a
  `proxy.conf.json`; empty removes it, left out keeps it.
- A description belongs to the application whose endpoints cover most of its operations; if no endpoint covers it,
  to the only application of the prefixes, otherwise to none.
- `httpWrappers`: the calls of the method count as requests with the verb, `url` is the index of the argument that
  holds the address. The requests inside the wrapper itself are not reported.
- `repository`: instead of a local folder, dddlens fetches the frontend like an application
  ([sources.md](sources.md)) at a fixed `commit` or `tag` into the folder for copies; `directory` is then the folder
  inside the repository (its root if left out). The web UI shows the code from that copy. A local repository can be
  named by its path relative to the workspace file, e.g. `url: ../shop`.

```yaml
frontends:
  - name: petclinic-angular
    repository: { url: "https://github.com/spring-petclinic/spring-petclinic-angular", commit: 9b5c39c0… }
    apis:
      - url: https://raw.githubusercontent.com/spring-petclinic/spring-petclinic-rest/3c1dadd3…/src/main/resources/openapi.yml
    prefixes:
      - { prefix: "http://localhost:9966", application: petclinic-rest }
```

Frontends are read in a run of all applications only, since their calls are matched with all of them.

**Wizard.** The wizard of the web UI recognises a frontend among the project folders by `package.json` (Angular as
dependency) and proposes its entry: the descriptions of interfaces the scripts of client generators read
(`openapi-typescript`, `openapi-generator-cli … -i`, `ng-openapi-gen`, `orval`), and the prefixes of the proxy
configuration (`proxyConfig` of `angular.json` or `proxy.conf.json`). A prefix goes to the application whose HTTP
port (`%dev.quarkus.http.port`, `quarkus.http.port`, `server.port` in `src/main/resources`) the target of the proxy
names, if exactly one does; otherwise the user chooses it. Prefixes without application are not written.

**Analysis.** `dddlens analyze` looks for frontends the same way below the folder of the workspace file and the
project folders of the applications (up to six levels, without `node_modules`, `target`, `build`, `.git`). It does not
change the workspace file: for each frontend the file does not name yet it prints the proposed entry, ready to copy;
a prefix whose application is not known carries a comment with the target of the proxy instead.

## What is read

| Technology | Read |
|---|---|
| Angular | routes (`Routes`, children, `loadComponent`, `loadChildren`, redirects) passed to `provideRouter`/`forRoot`/`forChild`; components with selector and template (inline or `templateUrl`), the component tree from the elements of the templates; the start component of `bootstrapApplication` or `bootstrap: [...]`, shown on every route; injection through the constructor and `inject()`; calls of members of injected services in code and in templates (`(click)="runs.retry(app)"`); the constructor of an injected service; `HttpClient` (`get`, `post`, `put`, `patch`, `delete`, `request`) and `new EventSource(url)` |
| NgRx Store | actions of `createAction` and `createActionGroup`, `store.dispatch(...)`, effects of `createEffect` as fields and as functional constants with the actions of `ofType` |
| NgRx SignalStore | the methods of `withMethods` of a `signalStore`, plain or made with `rxMethod`, with the services injected as defaults of parameters or as local constants |

Addresses are evaluated from the code: strings, template literals, `+`, constants (also imported ones, e.g. of
`environment.ts`), fields with a constant value, properties of constant objects, and the parameters of helper
methods of the class up to a depth of three (`this.get(url)` → `this.http.get(url)`). Parts only known at run time
become `{…}`, also in `encodeURIComponent(...)`. An address whose start is unknown is no guess: the call is reported
as unresolved.

**Generated clients.** A class from a file with the note of a generator of clients (OpenAPI Generator,
`ng-openapi-gen`, …) – in the project or in a package under `node_modules` – is a generated client: a call
`client.placeOrder(...)` is a call of the operation `placeOrder`. The requests inside the generated code are no use
of their own.

**Missing packages.** Packages the frontend imports whose code is not under `node_modules`, e.g. a design system
of the company, are listed in the report; their components are external components. Frameworks and the platform
(`@angular/…`, `@ngrx/…`, `rxjs`) need no code.

Files below `node_modules`, `dist`, `.angular`, `target`, `e2e`, tests (`*.spec.ts`) and declaration files
(`*.d.ts`) are not read. If the projects of `angular.json` name their source folders (`sourceRoot`), only these
are read; documentation beside the application is no part of it. Routes may be put together from constants of
other files (`...ownerRoutes`).

## Matching

1. A call is matched by its prefix to an application and by its verb and the shape of its path – placeholders
   compare equal – with an operation of the descriptions of that application; a call of a generated client by the
   `operationId`.
2. An operation is matched with an endpoint of the application by verb and path, or by the name of the method of a
   generated interface that is its `operationId`.
3. A route reaches the calls of its components, of the services they use, of the actions they dispatch and the
   effects these trigger, and of the methods of signal stores.

Only what the code proves is connected. What does not fit is a finding:

| Finding | Meaning |
|---|---|
| `unused-operation` | an operation of a description no call of the frontend uses |
| `no-endpoint` | a call that fits no operation, or an operation the application has no endpoint for |
| `unresolved-call` | a call whose address is not known from the code |
| `unreachable-call` | a call no route reaches |
| `ambiguous` | a call more than one operation fits |

## Outputs

- **System overview**: the frontend is an application; each of its services that calls interfaces is connected with
  the offered interfaces of the applications it uses, labelled with the operations. An external system of kind
  `frontend` with the name of a read frontend is replaced together with its declared relationships
  (`frontend-replaces-external`); a frontend that cannot be read stands without connections (`frontend-not-read`).
- **System report**: per frontend the routes with the number of calls they reach and the findings at them, the
  descriptions per application, the missing packages and all findings.
- **System export** (`system.json`): the section `operations` per frontend with the operations, their callers and
  endpoints, the calls without operation and the findings.

## Security

The analysed code is never executed. The compiler of TypeScript (`typescript.js`, Apache-2.0, carried by the module
`dddlens-typescript-runtime`) runs in GraalJS in a sandbox: no access to the host, to files, processes, threads,
the environment or other languages. dddlens hands it the texts of the files and gets JSON back.

## Example

`dddlens-examples/shop-web` is a web shop in front of the example system: `HttpClient` with helpers, a generated
client, routes loaded on demand, NgRx Store, a SignalStore, a wrapper and a missing design system. Its calls reach
the order and the payment service; cancelling an order has no endpoint and listing orders no caller – two findings.
The self description reads the web UI of dddlens as frontend `dddlens-web` (`src/dddlens/dddlens-workspace.yaml`).
