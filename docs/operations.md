# Operations view

dddlens reads how the applications of a workspace are delivered: Helm charts with their values per environment,
the Argo CD definitions that name them, the Kubernetes resources the charts render and the software catalogue
(Backstage `catalog-info.yaml`). It links them to the code: which resources belong to which application, which
configuration property gets which value in which environment, which endpoint is reachable from outside, which call is
allowed by the network and mesh rules.

Nothing runs against a cluster. dddlens reads Git repositories, renders the charts on this computer and interprets
the manifests. Secrets appear with their name and keys, never with values.

## Workspace

The section `deployments` of the workspace file names where the deliveries are described. Without it nothing changes
and the module for operations is not loaded.

```yaml
deployments:
  sources:
    - repository: https://github.com/example/shop-deploy.git   # delivery definitions (Argo CD)
      ref: main
      paths: [apps/]                    # optional; default: the whole repository
    - repository: https://github.com/example/order-service.git # charts without a definition
      ref: v1.4.0
      charts:
        - path: charts/order
          environments:
            - name: test
              namespace: shop-test
              values: [charts/order/values-test.yaml]
  repositories:                         # maps URLs named in the definitions
    - from: https://git.internal.example/
      to: https://github.com/example/   # or a local path
  environments:
    pattern: "shop-(?<name>.+)"         # environment name from the namespace
    from: namespace                     # namespace | application
  timeout: 60s                          # per chart
  helm: /usr/local/bin/helm             # optional; installed helm as fallback
  buildDependencies: false              # optional; default true: fetch missing dependency charts during runs
catalogs:                               # further catalogue files besides <application>/catalog-info.yaml
  - ../catalog/all.yaml
```

A `Location` of the catalogue names its files relative to itself or by the address of their web view in a Git host:
GitHub (`…/blob/<ref>/<path>`), GitLab (`…/-/blob/<ref>/<path>`) and Bitbucket Data Center
(`…/projects/<P>/repos/<r>/browse/<path>?at=<ref>`, fetched from `…/scm/<p>/<r>.git`). dddlens fetches the repository
at that state, without `at` its default branch, and reaches it over `deployments.repositories` like the definitions.
An address of another form, or one that cannot be fetched, is the finding `catalog-reference-missing`, which names
the address and the key to map it. Every entry keeps its links (title and address); the catalogue card of an
application in the Web UI also shows the links of its product system and business area, and the catalogue tables of
the Web UI, the system page and the system report have a column „Links“.

| Key | Meaning |
|---|---|
| `deployments.sources[].repository`, `ref`, `paths` | repository with delivery definitions or charts; fetched as a copy like the applications; `ref: HEAD` takes the state the repository has checked out, e.g. `repository: ../..` for charts next to the code |
| `deployments.sources[].charts` | charts without a definition: `path`, per environment `name` (the name of the environment), `namespace` and `values` in order; the `values.yaml` of the chart always applies. `path` may also name a folder without `Chart.yaml` or a single YAML file of plain manifests, e.g. the rules of a service mesh. A chart named here is always delivered, also when it belongs to no application of the workspace; its resources then appear as unassigned |
| `deployments.repositories` | maps the URLs of the definitions to reachable ones; the longest prefix wins. Pages and `system.json` name a repository as the workspace file or the definition writes it, and a local folder relative to the workspace file |
| `deployments.environments` | how the name of an environment is formed: named groups of `pattern`, joined with `-` |
| `deployments.timeout` | time limit for rendering one chart, default 60 s |
| `deployments.helm` | an installed `helm` used when the built-in library is not available |
| `deployments.buildDependencies` | `true` (default): a run fetches the missing dependency charts of a chart once into its copy, like `helm dependency build`, and renders them along; this contacts the repositories the charts name. `false` keeps runs offline |
| `applications[].deployment.images`, `charts` | only when catalogue and image name are not enough to assign resources |

`dddlens analyze` and the wizard of the web UI propose the section for a workspace file that has none: per project
the folders with definitions of deliveries (such as Argo CD applications), or else its Helm charts with an environment
per file `values-<environment>.yaml` next to them, read at the state the project has checked out (`ref: HEAD`) or at
the commit of a fetched repository. Definitions are recognised by the extensions for deliveries: they are loaded for a
workspace that names `deployments` or with `--plugin de.kimmlingen.dddlens:dddlens-deployment:<version>`; without them
only the charts are proposed. `dddlens analyze` prints the section; the wizard writes the sources the user keeps.

The module comes from the Maven repository like the renderers ([rendering.md](rendering.md)). If it cannot be
resolved, e.g. without network access and not in the local Maven repository, dddlens does not stop: the run reports
the finding `deployment-not-rendered` with the reason, the web UI starts all the same and its operations view explains
the finding instead of the environment matrix.

## What is read

| Source | Read |
|---|---|
| Argo CD `Application` | one or several sources, `helm.valueFiles` in order, `$values` references, `releaseName`, destination; `directory.recurse` for an application of applications |
| Argo CD `ApplicationSet` | list generator; the placeholders of the template are filled per element |
| Helm chart | rendered with the values in order, release name and namespace; each resource keeps its template file and line |
| Kubernetes | Deployment, StatefulSet, DaemonSet, Job, CronJob, Service, Ingress, ConfigMap, Secret, PersistentVolumeClaim, NetworkPolicy, HorizontalPodAutoscaler, ServiceAccount, Role, RoleBinding, PodDisruptionBudget, ServiceMonitor, PodMonitor, PrometheusRule, ExternalSecret |
| OpenShift | Route, DeploymentConfig |
| Istio | VirtualService, DestinationRule, Gateway, AuthorizationPolicy, ServiceEntry, PeerAuthentication, Sidecar |
| Backstage | `catalog-info.yaml` with Component, System, Domain, API and Location; `spec.definition` of an `API` entry (`$openapi`, `$text`, `$yaml` relative to the catalogue file, or the description itself) becomes a contract of the system ([workspace.md](workspace.md#specifications-as-contracts)), an empty definition none; `spec.system` of a component is the system of the application, frontend or external system of the same name unless the workspace names one ([workspace.md](workspace.md#systems-of-the-boxes)) |

The knowledge of each technology lies in an extension of the module `dddlens-deployment`, see
[extensions.md](extensions.md). The command line, the web UI and the Maven plugin do not bring the module along: it is
resolved, with the Helm library for the platform of the computer, from the Maven repositories (`settings.xml`, in the
Maven plugin those of the running build) the first time a workspace names `deployments`. Without network access it
must be in the local repository. A workspace without `deployments` resolves nothing.

Charts are rendered with the Helm library of that module. When it is not available for the computer, dddlens
uses an installed `helm` (`deployments.helm` or the path). Without either the deliveries appear without resources
and with a finding that names what is missing.

dddlens renders only charts it finds in the repositories; it fetches nothing else, with one exception: the
dependency charts of a chart, see below. A chart whose dependencies (`dependencies` in `Chart.yaml`, or `requirements.yaml`
for `apiVersion: v1`) are not in its folder `charts/`, as a folder or as an archive, is rendered without them, as
a copy that leaves them out; each missing one is a finding `chart-dependency-missing` with the chart, the dependency
and its version. The resources of the dependencies are then missing from the tree; if the templates of the chart
itself need what a dependency brings, the delivery stays unrendered with the message of Helm.
dddlens renders the dependency charts along when they lie in `charts/`: as the archives
`charts/<name>-<version>.tgz` that `helm dependency build` writes, or unpacked as folders `charts/<name>/`.

**Fetching dependency charts.** By default a run fetches the missing dependencies of a chart itself, once per chart
and state, like `helm dependency build` in the copy of the repository, and renders the chart again with them. This
contacts the repositories the chart names (HTTP repositories and OCI registries), with the configuration of Helm of
the user who runs dddlens: `repositories.yaml`, registry logins and the cache of Helm. dddlens keeps no credentials
of its own; a repository that asks for a login needs `helm repo add` or `helm registry login` beforehand. Each
chart gets at most 30 seconds, so that a run without network access is not held up. When fetching fails, the
finding `chart-dependency-missing` says why: `unreachable` (no network, proxy, wrong address), `unauthorized`
(login missing), `unknown chart` (name or version unknown to the repository), `timeout` or `failed` with the
message of Helm; the run goes on without the dependency. `deployments.buildDependencies: false` switches fetching
off, e.g. for runs that must stay offline; the settings of the Web UI offer the same switch.

The card of the chart in the tree names the missing ones, and the Web UI shows the hint above the tree and at the
finding. Above the tree the button **Fetch dependency charts** fetches them on demand, also with the switch off, and
says why if that fails; **Run again** then renders the tree with them.

## Outputs

| Output | Content |
|---|---|
| Diagram `deployment-<environment>-<application>` | the tree of resources: definition, chart and values on the left, below them the processes of the application (BPMN, see [processes.md](processes.md)), per namespace a frame with one row per group (workload, service and access, configuration, network and mesh, observation, other); icons per kind, findings in red, links into the sources |
| System report and system page | section „Operations“ with the environment matrix: chart, version and images per application and environment, each linked to its tree, grouped by the product system the catalogue names; a cell that differs from the environment before is marked; the table „Processes in the environments“ with one row per process of a delivered application, linked to its section on the page of the application, and per environment the version of the application that delivers it, linked to its tree and marked where it differs from the environment before; the table „Network and mesh“ with the rules at the connections; the catalogue with owner, lifecycle and interfaces |
| System diagram | the connections carry the rules of network and mesh: retries, timeouts, mTLS, permissions; a rule that holds only in some environments names them |
| Page of an application | section „Operations“ with environments, namespace, chart and state, and the workloads with image, replicas, limits and probes |
| Web UI | `#/deployment` with the matrix and the processes in the environments; the tree per application and environment with the tabs resources, properties, reachability and compare (`?with=<environment>`); the catalogue entry on the page of the application |
| `system.json` | sections `deployment` and `catalog`, see [model-export.md](model-export.md#operations-in-systemjson) |

### Properties per environment

The tab „Properties per environment“ and the section of the page of an application show, per environment, the value
of every key of the configuration the application reads, and the way it gets there. The keys are

1. those the **code** reads: `@ConfigProperty` on fields and parameters (MicroProfile, Quarkus), Spring `@Value`, and
   the methods of a `@ConfigMapping` interface below its prefix (name from `@WithName` or in kebab case, default
   from `@WithDefault`), as far as they can be seen without a build;
2. those `application.yaml`/`.yml`/`.properties` give a placeholder `${…}`, whose value comes from outside;
3. those the message channels name, as before.

The column „Read by“ names the channels and the places in the code, as class and member (`OrderClient.timeout`),
each linked to its class. A key that nothing in the environment and nothing in the configuration files sets takes
the default the code names („default in the code“). Only a key without either is the finding
`property-without-value`. The keys with their defaults and readers are in `model.json` (`adapters.configuration`),
their values per environment in `system.json` (`deployment.properties`).

Every origin of a value links to its source:

| Origin | Where it leads |
|---|---|
| configuration file | the line of `application.yaml`, `application-<profile>.yaml` or `.properties` in the sources of the application that writes the key, also when only the default of a placeholder `${NAME:default}` applies or a variable overrides it (column „Configuration file“) |
| chart | the entries of the templates the value passes, i.e. the variable in the workload (`env`) and the key of the ConfigMap or Secret (column „Origin“), and the line of the values file that wins (column „File“) |
| code | the member that reads the key, also for the default of the code (column „Read by“) |

The links lead to the page of the file on the Git host at the analysed commit, with the line. Where the host is not
known, the place stays text, on the pages as in the Web UI: outputs never name a folder of the machine that wrote
them ([documentation pages](documentation-pages.md#links-into-the-sources)). The file of the configuration is found in `src/main/resources` of the module whose classes are analysed, also when
dddlens compiled the sources itself or reads the classes from an archive (then the module whose file has the same
content), otherwise as the only file of that name in the sources of the repository. Its path is relative to the project
folder, which is the root of the repository whenever a link is possible; a project in a sub folder of a larger
repository gets no link. Without the sources, e.g. when only
artifacts are analysed, only its name is known, and it stays without link. In the flow of the value in the Web UI the
same places are links, and the arrow „↗“ next to a reader opens its line. In `system.json`, `place` names the file by
its path in the repository of the application and `entries` the lines of the templates. The repository and commit
are in the `model.json` of the application (`application.revision`).

### Operations reached from outside

The reachability names per access the operations of the application its path reaches, as `METHOD /path`. Each
operation leads to the offered interface that has it: in the Web UI to the page of the interface with the operation
marked and focused, on the page of the application to the section of the interface; the search finds the endpoints
of offered interfaces as operations with their method (`Operation: GET`) and leads to the same place. An operation
reached and an endpoint in the code are the same when

1. the methods are equal, apart from case, and
2. the paths are equal after normalising (leading slash, no trailing or doubled slashes, without query), with every
   placeholder alike whatever its name (`{oeId}`, `{id}`, `:id`), **or** one path ends with the other at a
   slash, so that a prefix of the application or of a gateway (`/api/orders/{id}` and `/orders/{id}`) does
   not matter. The root path `/` alone matches only itself.

An operation without such an endpoint links to the search for its path.

### Many environments

From **8 environments** on, the environment matrix and the table „Processes in the environments“ are turned: one
row per environment, one column per application or per process (named with its application). The rows are grouped
by the first of these rules that groups:

1. **Cluster** the deliveries go to (`destination` of an Argo CD application), when at least two clusters are named
   or some environments have none; those without come last under „Without cluster“.
2. **Start of the name:** the first named group of `deployments.environments.pattern` if it names several,
   otherwise the text before the first `-` (`dev-a`, `dev-b` → `dev`). A start only one environment has is no
   group; such environments come last under „Further environments“.
3. **Folder** of the delivery definitions, when all deliveries of an environment are defined in one folder.

Without any of them there are no groups. The web UI and the HTML pages show each group as one that opens and
closes (by keyboard, too); Markdown and AsciiDoc show the title of the group above its table. Below 8 environments
the tables keep one column per environment.

## Findings

| Category | Code | When |
|---|---|---|
| `deployment-not-rendered` | DDDLENS-160 | rendering failed or no tool to render is available |
| `deployment-reference-missing` | DDDLENS-161 | a definition names a repository, branch, chart or values file that does not exist |
| `values-not-delivered` | DDDLENS-162 | a values file next to a chart is used by no definition |
| `deployment-duplicated` | DDDLENS-163 | the same chart is delivered twice into one namespace |
| `deployment-unassigned`, `deployment-ambiguous` | DDDLENS-164, -165 | a workload cannot be assigned to an application, or to several |
| `workload-without-limits`, `workload-without-probes` | DDDLENS-167, -168 | a workload has no resource limits or no probes |
| `image-without-fixed-state` | DDDLENS-169 | an image has no tag, `latest` or no digest |
| `service-without-workload` | DDDLENS-170 | the selector of a service matches no workload |
| `access-without-endpoint` | DDDLENS-171 | a rule of an access from outside leads to no operation of the application |
| `management-endpoint-exposed` | DDDLENS-172 | health, metrics or an interface browser are reachable from outside |
| `call-without-permission` | DDDLENS-173 | a call of the code is not permitted by the rules of network and mesh |
| `permission-without-call` | DDDLENS-174 | a rule of network or mesh permits a call no code makes |
| `retry-duplicated`, `timeout-duplicated` | DDDLENS-175, -176 | the mesh and the client in the code both retry, or both limit the time |
| `catalog-api-not-in-code`, `code-api-not-in-catalog` | DDDLENS-177, -178 | the catalogue names an interface the code neither offers nor uses, or the other way round (only when the entry names interfaces in that direction) |
| `property-without-value` | DDDLENS-166 | a key the application reads gets no value in an environment: nothing sets it there, the configuration files give none and the code names no default |
| `catalog-reference-missing` | DDDLENS-179 | a catalogue location points to a file that does not exist, to a web address of no known form or to a repository that cannot be fetched; the message names the address and `deployments.repositories` |
| `catalog-image-without-workload` | DDDLENS-180 | the catalogue names an image no delivered workload runs |
| `chart-dependency-missing` | DDDLENS-181 | a chart depends on a chart that is not in its folder `charts/` (chart, dependency, version, repository); dddlens renders the chart without it, and if its own templates need what the dependency brings, the rendering fails as well |
