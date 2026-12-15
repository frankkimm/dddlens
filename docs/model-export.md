# Model export (`model.json`)

Every run writes the architecture model as a JSON document next to the assignment report. The report is for people,
the export for tools: it contains the same types, roles, sources and findings in a fixed, versioned structure.

> **Status:** format version 1. While dddlens is 0.x the format may still change.

## File

| Property | Value |
|---|---|
| Name | `model.json`; with `output.fileNames: legacy-de` it is `modell.json` |
| Encoding | UTF-8 without BOM, line feeds, final line break, indented by two spaces |
| Written | on every run, also when the model has errors; not with `output.modelExport: false` |
| Deterministic | two runs on the same input produce byte-identical files; no time stamps, no absolute paths, no version of dddlens |

Switching the export off also removes an export of an earlier run from the output directory.

`dddlens diff` compares two exports, also of earlier dddlens versions with the same format version, and reports what
changed in the architecture ([diff.md](diff.md)).

## Structure

```json
{
  "formatVersion": 1,
  "generator": { "dddlens": "0.3.0" },
  "language": "en",
  "application": {
    "basePackage": "com.example.shop",
    "version": "1.0.0",
    "scope": ["domain..", "application.."],
    "ignoredPackages": [],
    "code": {
      "files": 184,
      "lines": 9120,
      "largest": [
        { "type": "com.example.shop.application.CheckoutService", "lines": 412 }
      ]
    }
  },
  "types": [
    {
      "name": "com.example.shop.domain.Order",
      "kind": "CLASS",
      "roles": [
        {
          "family": "DDD",
          "role": "AGGREGATE_ROOT",
          "source": { "kind": "YAML_CLASS", "ref": "classes[0]", "priority": 0 },
          "details": { "identityField": "id" },
          "overruled": [
            { "role": "ENTITY", "source": { "kind": "YAML_RULE", "ref": "entities", "priority": 0 } }
          ]
        }
      ],
      "placement": { "layer": { "name": "Domain", "abbreviation": "d" }, "module": "shop-domain" }
    }
  ],
  "relations": [
    {
      "from": "com.example.shop.domain.Order",
      "to": "com.example.shop.domain.OrderId",
      "kind": "IDENTIFIED_BY",
      "label": "id",
      "cardinality": "ONE"
    }
  ],
  "findings": [
    {
      "category": "UNASSIGNED_IN_SCOPE",
      "code": "DDDLENS-103",
      "severity": "WARNING",
      "type": "com.example.shop.domain.Draft",
      "message": "com.example.shop.domain.Draft has no role."
    }
  ]
}
```

The example is shortened to one line per small object; the file itself puts every field on its own line.

## Fields

| Path | Type | Meaning |
|---|---|---|
| `formatVersion` | number | version of this format |
| `generator.dddlens` | text | version of dddlens that wrote the export; left out if unknown |
| `language` | text | language of the finding messages (`en` or `de`), from `output.language` |
| `application.basePackage` | text | base package of the configuration; empty if none is set |
| `application.version` | text | version of the application (project version of the goal, version of the application in a workspace); left out if unknown |
| `application.scope` | list of text | package patterns in scope, as configured |
| `application.ignoredPackages` | list of text | package patterns left out, as configured |
| `application.revision` | object | state of the documented project: `commit` (full hash), `dirty` (uncommitted changes) and `repository` (web address of its repository without credentials, for links into the sources; left out if unknown); left out unless the project folder is the root of a Git repository or the repository was fetched; the history of the web UI names it |
| `application.code` | object | key figures of the code, collected while reading the source folders of the analysed modules (main code, without tests and without code generated into `target` or `build`): `files` (source files), `lines` (lines with content, blank lines do not count) and `largest` (the five largest source files with `type` and `lines`, largest first); left out when only archives were read |
| `types[]` | list | every type with a role and every type in scope without one, sorted by name |
| `types[].name` | text | qualified name |
| `types[].kind` | text | `CLASS`, `ABSTRACT_CLASS`, `INTERFACE`, `RECORD` or `ENUM` |
| `types[].roles[]` | list | effective roles, family `DDD` before `HEXAGONAL`; empty for a type without role |
| `types[].roles[].family` | text | `DDD` or `HEXAGONAL` |
| `types[].roles[].role` | text | the role, see [configuration](configuration.md#roles) |
| `types[].roles[].source.kind` | text | `CODE_MARKER_DLC`, `JMOLECULES`, `YAML_CLASS`, `YAML_RULE`, `HEURISTIC` or `CONVENTION` (`ref` names the convention, e.g. `profileRules:hexagonal`) |
| `types[].roles[].source.ref` | text or `null` | where exactly: marker interface, annotation, rule or single assignment |
| `types[].roles[].source.priority` | number | priority of the source (for rules of the configuration) |
| `types[].roles[].details` | object | set details of the role, keys sorted; `{}` if there are none |
| `types[].roles[].overruled[]` | list | assignments of the same family that did not take effect, in order of precedence |
| `types[].placement.layer` | object | layer of the type with `name` and `abbreviation`; left out without layer (types in or outside the base package) |
| `types[].placement.module` | text | module the type was read from (archive without version, or build module of a class directory); left out if unknown |
| `relations[]` | list | relations between types, in the order of the model |
| `relations[].kind` | text | kind of relation, e.g. `CONTAINS`, `MANAGES`, `PROCESSES`, `USES` |
| `relations[].label` | text or `null` | label, e.g. the field name |
| `relations[].cardinality` | text | cardinality, e.g. `ONE` |
| `findings[]` | list | all findings of the run, sorted as in the report |
| `findings[].category` | text | category, e.g. `CONFLICT_CODE_YAML` |
| `findings[].code` | text | error code, e.g. `DDDLENS-101`; independent of the language |
| `findings[].severity` | text | `ERROR`, `WARNING` or `INFO`; already raised in strict mode |
| `findings[].type` | text or `null` | affected type |
| `findings[].message` | text | message in the language of the export, as in the report, without the code |
| `types[].partition` | object | declared part of the type: `name` and `basis` (`CLASS`, `AGGREGATE` or `PACKAGE`); left out without part |
| `types[].fields` | object | fields of the type by name with the qualified name of their type, in the order of declaration; left out without fields |
| `partitionKind` | text | `area`, `subdomain` or `bounded-context`; left out without declared parts |
| `partitions[]` | list | declared parts in the order of the configuration; left out without declared parts |
| `partitions[].name`, `.abbreviation` | text | name and abbreviation in diagrams |
| `partitions[].kind` | text | `REGULAR` or `COMMON` (the shared part) |
| `partitions[].description`, `.classification` | text | left out if not declared |
| `partitions[].types` | number | number of types of the part |
| `partitions[].relations[]` | list | used parts: `upstream`, `kind` (or `null`), `declared`, `declaredOnly`, `evidence` (number of uses) |
| `foreignConcepts[]` | list | declared concepts of other systems: `owner`, `types`, `usedBy[]` with `partition` (`null` without parts), `concepts` and `types`; left out without declaration |

See [bounded-contexts.md](bounded-contexts.md) for the parts.

Details of a role are written only when set: `aggregate`, `diagramGroup`, `identityField`, `identityOf`,
`projectionOf`, `query`, `readModel`, `readsFrom`, `valueType`, `writesTo`. Types appear as qualified names, sets of
types as lists.

## Compatibility

- Readers must ignore unknown fields. New optional fields do not raise `formatVersion`.
- Readers must tolerate unknown values of enumerations, e.g. a new role.
- `formatVersion` is raised when a field is removed, changes its meaning or type, or when a reader of the older
  version would misread the file.
- Use `code` and `category` to evaluate findings; `message` is text for people and depends on `language`.

Not part of version 1: fields and methods of the types of the role model.

## Section `adapters`

If the configuration has a section `adapters`, the document ends with the adapters at the edges of the application.
Without it the section is left out.

```json
"adapters": {
  "inbound": [
    {
      "type": "com.example.shop.adapter.in.OrderResource",
      "apis": [
        {
          "type": "com.example.shop.api.OrdersApi",
          "operations": [
            { "name": "placeOrder", "returnType": "OrderDto", "parameters": [ { "name": null, "type": "OrderRequest" } ] }
          ]
        }
      ],
      "services": ["com.example.shop.application.port.in.PlaceOrderUseCase"],
      "requestModels": ["com.example.shop.api.model.OrderRequest"],
      "mappers": ["com.example.shop.adapter.in.OrderApiMapper"]
    }
  ],
  "outbound": [
    {
      "type": "com.example.shop.adapter.out.OrderJpaAdapter",
      "ports": ["com.example.shop.application.port.out.OrderPort"],
      "clients": [
        {
          "type": "com.example.shop.adapter.out.CatalogClient",
          "operations": [ { "name": "find", "returnType": "Article", "parameters": [ { "name": "id", "type": "String" } ] } ],
          "requestModels": [],
          "responseModels": ["com.example.shop.adapter.out.Article"]
        }
      ],
      "repositories": [
        { "type": "com.example.shop.adapter.out.OrderRepository", "manages": "com.example.shop.adapter.out.OrderEntity", "uses": [] }
      ],
      "mappers": ["com.example.shop.adapter.out.OrderEntityMapper"],
      "entities": []
    }
  ],
  "persistence": {
    "entities": [
      {
        "type": "com.example.shop.adapter.out.OrderEntity",
        "table": "orders",
        "members": [ { "name": "id", "type": "UUID", "kind": "PRIMARY_KEY", "column": "id" } ],
        "embeddedKeys": [],
        "collectionTables": []
      }
    ],
    "foreignKeys": [
      { "name": "fk_line_order", "baseTable": "order_line", "baseColumns": "order_id", "referencedTable": "orders", "referencedColumns": "id" }
    ]
  },
  "mappings": [
    { "mapper": "com.example.shop.adapter.out.OrderEntityMapper", "source": "com.example.shop.domain.Order", "target": "com.example.shop.adapter.out.OrderEntity" }
  ]
}
```

| Path | Meaning |
|---|---|
| `inbound[]` | inbound adapters, sorted by type name |
| `inbound[].apis[]` | interfaces the adapter offers; `operations` is empty if the interface is not on the class path |
| `…operations[]` | operations as declared: `name`, `returnType`, `parameters[]` with `name` (or `null`) and `type`; types in short form without packages; `http` with `method` and `path` if the operation declares them with Jakarta REST annotations (for offered interfaces with the class path of the adapter, if it declares one) |
| `inbound[].services[]` | use cases and application services the adapter calls |
| `inbound[].requestModels[]` | API models in the parameters of the adapter |
| `outbound[]` | outbound adapters, sorted by type name |
| `outbound[].ports[]` | ports the adapter implements |
| `outbound[].clients[]` | clients of partner systems with the operations of the partner interface and its models as `requestModels` and `responseModels` |
| `outbound[].repositories[]` | repositories with the persistence type they manage (`manages`, may be `null`) and further ones they refer to (`uses`) |
| `outbound[].entities[]` | persistence types the adapter itself refers to |
| `…mappers[]` | mappers an adapter uses |
| `persistence.entities[]` | persistence types with `table`, `members[]` (`kind`: `COLUMN`, `PRIMARY_KEY`, `EMBEDDED_KEY`, `COLLECTION`), `embeddedKeys[]` and `collectionTables[]` |
| `persistence.foreignKeys[]` | foreign keys of the schema in order of their creation |
| `mappings[]` | mappings of all recorded mappers: `mapper`, `source`, `target` |
| `configuration[]` | the keys of the configuration the application reads, left out without any: `key`, `codeDefault` (the default the code names; left out without one) and `readers` (the places in the code, `<class>#<member>`; empty for a key only a placeholder `${…}` in `application.yaml`/`.properties` names) |

## Use cases

With the use case views on (default, [use-case-views.md](use-case-views.md)) the export has a section `useCases`, one
object per use case: `entry` (qualified name), `entryKind` (`USE_CASE`, `SERVICE`, `MESSAGE_RECEIVER`), `channel` of
a receiver, `operations` of its callers, `input`, `kind` (`READ`, `WRITE`, `UNKNOWN`; see
[use-case-views.md](use-case-views.md#reading-or-writing-use-cases)), `participants` (`type`,
`layer`, `part`, `reach`), `aggregates` (`aggregate`, `access`), `endpoints` (`kind`, `name`, `detail`, `access`,
and `accessSource: configuration` only for a table whose access is set in the configuration),
`openEnds` (`at`, `reason`), in a workspace `continuations` (`application`, `via`, `certainty`, compact
`useCases`), `edges` (`from`, `to` – a qualified name or `KIND:name` of an endpoint –, `viaInterface` when it reaches
one of several implementations) and `steps`, the calls that make the edges between types (`from`, `method`, `to`,
`called` and `line` of the call when the class file names lines). The section is left out when the views are switched
off; `edges` and `steps` are left out when empty; the format version stays 1.

The table endpoints carry `uses` when the names of the port methods tell what the use case does with the entries:
`INSERTS`, `READS_ENTRIES`, `CONSUMES`. The section `handoverPaths` lists the paths of handovers over tables that end
at a channel ([events.md](events.md#handovers-over-tables)): `channel`, `sender` (the use case that sends),
`triggers` (the first use cases of the path), `handovers` (`table`, `writer`, `reader`) and the `messageTypes` of the
channel; left out when empty.

The channels of the applications with their configuration key, values per profile, target, contract channel and
basis, and the contract channels of the AsyncAPI descriptions are in `system.json` ([events.md](events.md#outputs)).

## Modules

With at least two analysed Maven modules ([modules.md](modules.md)) the export has a section `modules`: `modules`
(`name`, `coordinate`, `analysed`, `layer`, `configured` if set in the configuration, `shares` with `layer`, `count`,
`percent`, `libraries` with the groups other than `OTHER`, `external` with the coordinates of the libraries, `group`
with the aggregating module it stands in if that is not the one of the project), `dependencies` (`from`, `to`,
`scope`, `assessment`: `OK`, `OUTWARD`, `ADAPTERS_COUPLED`, `NOT_ASSESSED`), `possibleParts` and, for modules cut by
subject, `cut` with `subjects` and `shared` (`name`, `aggregating`, `modules`, `layers`). Without modules the section is
left out; the format version stays 1.

## Diagrams

The section `diagrams` names every diagram with an image written: `kind`, `id`, `title`, `subject` (the type it
centres on, the part of a part diagram), `types` (all adapters of a group), `nomnoml` and `plantUml` (paths of the
images relative to the output directory). A diagram of inbound adapters lists in `implements` the offered interfaces
the shown adapters implement, one of outbound adapters the ports; with them the web UI shows the diagram of a
controller at its interface and that of an adapter or group at its port, also with the adapters outside the scope. A
diagram of an inbound adapter without offered interface belongs to the use cases the adapter calls. `implements` is
left out for other diagrams; exports written before it show these images only at the adapters.

## Processes

With BPMN models ([processes.md](processes.md)) the export has a section `processes`; without any it is left out and
the format version stays 1.

| Path | Meaning |
|---|---|
| `processes.processes[]` | every process by key: `id`, `name`, `executable`, `deployed`, `deployedBy` (applications), `differences` (elements only some versions have) and `versions` |
| `processes.processes[].versions[]` | one per model file, the leading one first: `path` (file in the project or the source), `application`, `source` (the model source of the workspace, left out for the project), `file` (the copy next to the export: `processes/<key>.bpmn`, `processes/<key>@<n>.bpmn`), `deployed`, `layout` (drawing or not), `notes`, `elements`, `flows`, `participants`, `messageFlows`, `messages`, `errors` |
| `….elements[]` | `id`, `name`, `kind`, `eventDefinition`, `parent`, `attachedTo`, `workType`, `dynamic`, `retries`, `companions`, `assignment`, `timer`, `calledProcess`, `decision`, `message`, `error`, `reads`, `writes`, `line` and the `bindings` to the code (`application`, `type`, `method`, `workType`, `typeSource`, `origin`); empty fields are left out |
| `processes.performers[]` | performers of the code: `type`, `method`, `workType`, `typeSource`, `kind` |
| `processes.openPerformers[]` | registrations whose work type cannot be told, with `file`, `line` and `reason` |
| `processes.deployments[]` | deployments in the code: `type`, `resources`, `processIds`, `source` |
| `processes.uses[]` | further uses of processes in the code (start, message, signal): `type`, `method`, `kind`, `value`, `source` |
| `processes.unusedPatterns` | patterns of the configuration that matched nothing |
| `processes.messageLinks[]` | messages of the processes connected to a channel: `process`, `message`, `channel` or `contract`, `basis` (`name` or `configuration`) |
| `processes.sends[]` | per performer the channels its code sends on, also through the types and adapters it reaches: `performer`, `channels` |
| `processes.called[]` | processes a call activity starts that another application of the workspace holds: `process`, `application`, `key` |
| `processLinks[]` (in `system.json`) | the process map: per process `application`, `process`, `name`, `deployed`, `performers`, `reached` (applications the performers call or whose channels they send on), `calls` (`element`, `process`, `application`, `key`), `messages` (`message`, `application`, `process`, `basis` `model` or `code`) , `stepCalls` (per step: `element`, `participant`, `kind` `application` or `external`, `interface` or `channel`, `client` and, where another application of the workspace calls, `caller`) and, for a deployed process, `deliveries` of its application (`environment`, `definition`, `chart`, `release`, `namespace`) |

The copies of the models lie next to the export, so the web UI and the drawings read the same text the export
describes. With `svg` the drawings lie beside them as `processes/<key>.bpmn.svg` ([rendering.md](rendering.md)).

## Operations in `system.json`

With deliveries in the workspace (`deployments`, see [operations.md](operations.md)), `system.json` carries two more
sections; without them the file stays as it was.

| Section | Content |
|---|---|
| `deployment.definitions[]` | the delivery definitions (Argo CD Application, ApplicationSet element, chart named in the workspace) with `kind`, sources, values in order and `origin` (repository, ref, file, line) |
| `deployment.environments[]` | `id`, `parts`, `namespace`, `cluster` |
| `deployment.deliveries[]` | per definition and environment: `chart` (repository, ref, commit, path, name, version), `values[]`, `namespace`, `applications`, `rendering`, `resources[]` with `kind`, `apiGroup`, `name`, `namespace`, `labels`, `references`, `template`, `line`, `application` and `concept` (its kind in `type`: `workload`, `service`, `access`, `configuration`, `secret`, `network-rule`, `call-permission`, `external-access`, `connection-rule`, `storage`, `scaling`, `described`; durations as text such as `5s`; a `secret` names its `keys` and with `extracted` the entries of a vault whose keys it takes over as a whole) and `processes`, the keys of the processes of the applications it delivers |
| `deployment.properties[]` | per application the properties of the configuration it reads (see [operations.md](operations.md#properties-per-environment)), with `key`, `channels` (the channels that name the property), `readers` (the places in the code, `<class>#<member>`) and `values[]` per environment: `environment`, `value` (the resolved name, e.g. of a queue; never the value of a secret), `source` (`FILE`, `VARIABLE`, `CONFIGURATION`, `SECRET`, `DEFAULT` for the default of the code, `NONE`), `profile`, `place` (the line of the configuration file of the application, `<path>:<line>`, the path in its repository where the sources are known, else the name of the file), `variable`, `holder`, `origins` (the lines of the files of values in the order Helm applies them) and `entries` (the lines of the templates of the chart the value passes: the variable of the workload, the key of the ConfigMap or Secret). The values belong to the delivery, not to the model of the application, so they are here and not in `model.json` |
| `deployment.reachability[]` | per application and environment the accesses from outside: `access`, `hosts`, `path`, the `operations` they reach and whether `management` endpoints are open |
| `deployment.meshRules[]` | the rules of network and mesh at the connections of the code: `from`, `to`, `environment`, `kind`, `text` (e.g. `3 retries, timeout 2s`) and the `resource` that holds the rule |
| `deployment.icons` | per resource kind the icon: `origin` (`OFFICIAL` or `OWN`), `svg`, `svgSmall`, `sprite` |
| `deployment.trees[]` | the drawing of each tree of resources as pages and the web UI show it: `environment`, `application`, `sources`, `frames` with `rows` per group, `edges`; each card with `kind`, `name`, `lines`, `findings` and its `target` (`SOURCE`, `APPLICATION` or `PROCESS` with the key of the process; the processes of the application stand as cards of kind `Process` after the sources) |
| `catalog` | `entries[]` of the software catalogue (Backstage) with `kind`, `name`, `owner`, `system`, `provides`, `consumes`, `file`, and `applications` (application → component) |

Secrets appear with their name and keys only, never with values.

## Contracts and systems in `system.json`

| Section | Content |
|---|---|
| `apiContracts[]` | each OpenAPI description of the workspace as a contract ([workspace.md](workspace.md#specifications-as-contracts)): `name`, `source` (relative to the workspace file, also for a file the catalogue names), `base` (the base path of the server), `version` (`info.version`, if given; two descriptions are one contract with the same source or else the same title and version), `operations` (`operationId`, `method`, `path`), `origins` (`type` `workspace`, `consumed`, `catalog` or `frontend` with `application`, `entity` and `file`, or `frontend`), `providers` (`application`, `declared`, `analysed` and per operation the `endpoint`, `endpointPath`, the `stage` of the match and `ambiguous`), `users` (`participant`, `declared`, `via` with `type` `client`, `processStep`, `frontend` or `declaration` and the client, process and step, and the reached `operations`) and `deviations` (`kind`, `application`, `subject`) |
| `systems[]` | the systems of the boxes: `name`, `title`, `origin` (`workspace` or `catalog`) and `color`; left out without systems |
| `participants[].system`, `frontends[].system` | the system of an application, external system or frontend; left out without one |

Readers of older exports take missing sections as empty.
