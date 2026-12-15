# Architecture diff

A pull request shows which lines changed, not what that means for the architecture: Did a port appear? Did a class
lose its role? Does the application now call another system? `dddlens diff` answers these questions by comparing two
model exports ([model-export.md](model-export.md)) and, for a workspace kept in git, the system overview.

The command only reads. It needs no database and no web interface, and it fits into any CI that can run Java.

## Command

```text
dddlens diff <from> <to> [options]
dddlens diff --workspace <workspace-file> --from <ref> [--to <ref>] [<application>...] [options]
dddlens diff --workspace <workspace-file> --code <application> --from <state> [--to <state>] [options]
```

The first form compares two model exports. Each argument is either an export file or an output directory that
contains `model.json` (or `modell.json` in the German naming scheme).

The second form compares two git states of a workspace. For each state, dddlens reads the workspace file and the
exports of that state, so an output directory that moved between the states is still found. Without `--to`, the
newer state is the working copy. dddlens runs only reading git commands (`rev-parse`, `cat-file`), so working copy,
index and branch stay as they are. Naming applications compares only those, and the system overview is left out.

The third form compares two states of the **code** of one application, e.g. a feature branch against `main` as the
check of a pull request, without any platform: only `git`. Its project directory must be the root of a git
repository. `--from` and `--to` name a branch, tag or commit; a branch that exists only on the remote is found as
`origin/<branch>`; without `--to` the newer state is what the project directory has checked out. Each state is
documented in a copy of its own below the folder for copies of the workspace (`checkouts`, `states/<project>/<commit>`),
cloned from the project repository, which is only read; the project directory, its branch and its changes stay as
they are. The way is that of `dddlens run`: with build, `--no-build` for the classes as they are, or `--source sources`;
by default as the workspace file says. Copies and their outputs stay and are used again for the same commit, so a
second comparison neither builds nor analyses; `dddlens clean` lists and removes them ([workspace.md](workspace.md)).
Nothing is committed. Both states naming the same commit give a note without comparison. A state from before the
project had its configuration is documented with the current one of the project directory; entries naming types that
state does not have yet are left out (a part left empty with them) and reported as `DDDLENS-134`, so that older
states can be compared with today's configuration.

| Option | Default | Meaning |
|---|---|---|
| `--output <directory>` | `dddlens-diff` | directory for `architecture-diff.md` and `architecture-diff.json` |
| `--stdout` | off | report to the standard output, no files |
| `--fail-on <list>` | empty | conditions for exit code `1`, separated by commas (see below) |
| `--language <en\|de>` | `en` | language of the report; the JSON result does not depend on it |
| `--max-length <characters>` | `60000` | maximum length of the report; `0` for no limit |
| `--code <application>` | – | compare two states of the code of this application (third form) |
| `--no-build`, `--source <auto\|classes\|sources>` | as the workspace file | with `--code`: how both states are analysed |

| Exit code | Meaning |
|---|---|
| `0` | compared, with or without changes; no condition of `--fail-on` met |
| `1` | at least one condition of `--fail-on` met |
| `2` | invalid input: a file or state is missing, an export is not valid, an export has a newer format version, the workspace lies in no repository, git is not installed, or a condition or application is unknown |

## What is compared

| Group | Changes |
|---|---|
| Types | added, removed, moved (same simple name, kind and roles in another package, if the pair is unambiguous), role changed, details changed |
| Assignment | the same roles come from another source, e.g. a single assignment instead of a rule; this does not count as role change |
| Placement | layer or module changed |
| Relations | added and removed relations between types, with kind and label |
| Edges of the application | inbound and outbound ports, inbound and outbound adapters, offered and used interfaces, operations with HTTP method and path, persistence types, tables, foreign keys |
| Findings | new and resolved findings, matched by code, category and type; the language of the messages does not count |
| System (workspace) | added and removed systems and changed states, added and removed connections with interface and client, relationships with a new kind or another origin of the kind |
| Deliveries (workspace) | per environment and application: charts with version and state, images of the workloads, values of the configuration (secrets only by their source), resources present in one state only; see [operations.md](operations.md) |

Two environments of one state, e.g. test against prod, are compared in the web UI: tab „Compare“ of the tree of
an application (`#/deployment/<environment>/<application>/compare?with=<environment>`) with the same groups as the
deliveries above.

Relations, edges and findings of a moved type are compared under its new name, so that the move appears once.

Exports of earlier dddlens versions with the same format version can be read. A part that one export does not
record is marked as not comparable, so it does not show up as a flood of added elements. This applies to the
edges of exports without `adapters` section from before the adapter model, and to the placement of exports without
layers and modules. In a workspace, an application that exists in only one state is listed as added or removed. An
application whose export is missing in one state is listed as not comparable.

## Report

`architecture-diff.md` is GitHub Markdown and can be pasted into a pull request as it is:

- a head with both states and the dddlens versions that wrote the exports,
- a summary in numbers, only with the rows that are not zero,
- one table per group in the order of the table above,
- the met conditions at the end.

Without any change, the report consists of the head and the sentence `No architectural change.`. Type names are
shown relative to the base package. A table with 16 or more rows is collapsible (`<details>`). If the report is
longer than the maximum length, the longest tables are shortened to their first rows. Each shortened table names
how many rows are left out, and these rows are still in the JSON result.

For a workspace, the report starts with a table of the applications, followed by the changes of the system overview
and one section per changed application.

## Result

`architecture-diff.json` (format version 1) contains all changes, also when the report is shortened. Lists are
sorted, type names are fully qualified, and there are no time stamps. Finding messages are left out, because they
depend on the language; readers use `code` and `category`. As with the model export, new fields can appear without a
new format version.

```json
{
  "formatVersion": 1,
  "kind": "application",
  "from": { "label": "main", "applicationVersion": "1.0.0", "generatorVersion": "0.1.0", "revision": null },
  "to": { "label": "feature", "applicationVersion": "1.0.0", "generatorVersion": "0.1.0", "revision": null },
  "sameApplication": true,
  "summary": { "typesAdded": 0, "rolesChanged": 1, "findingsNew": 1, "newUnassigned": 1, "…": 0 },
  "types": [ { "type": "com.example.order.domain.OrderLine", "previousName": null, "kinds": ["ROLE_CHANGED"],
               "before": { "roles": ["ENTITY"], "details": {}, "sources": ["YAML_CLASS classes[1]"],
                           "layer": "Domain", "module": null },
               "after": { "roles": ["VALUE_OBJECT"], "…": "…" } } ],
  "relations": [ { "change": "added", "from": "…", "to": "…", "kind": "CONTAINS", "label": "lines",
                   "cardinality": "MANY" } ],
  "edges": { "state": "compared", "missingIn": [], "changes": [ { "change": "added",
             "category": "OUTBOUND_PORT", "subject": "…", "owner": null } ] },
  "placement": { "state": "not-comparable", "missingIn": ["from"] },
  "findings": [ { "change": "new", "code": "DDDLENS-103", "category": "UNASSIGNED_IN_SCOPE",
                  "severity": "WARNING", "type": "…" } ],
  "failedConditions": ["new-unassigned"]
}
```

A workspace result has `"kind": "workspace"`, `name`, `from`, `to`, `applications` (each with `name`, `state`
`compared`/`added`/`removed`/`not-comparable`, `reason` and `diff` as above), `system` with `participants`,
`interfaceRelations` and `contextRelations`, or `null` with `systemSkippedReason` (`selection` or `missing`).

## Conditions

| Condition | met if |
|---|---|
| `new-unassigned` | a new finding names a type in scope without role |
| `new-findings` | there is a new finding |
| `new-errors` | there is a new finding of severity `ERROR` |
| `role-changed` | a type changed its role |
| `removed-type` | a type was removed |
| `new-system-relation` | the system overview has a new connection between two systems |
| `any` | anything changed |

## In a CI

The command line comes as the start artifact `dddlens-<version>.jar` (see [workspace.md](workspace.md#command-line)).
In the documentation repository of a workspace:

```bash
dddlens diff --workspace dddlens/dddlens-workspace.yaml --from origin/main --stdout > architecture-diff.md
# post architecture-diff.md as comment of the pull request with the tool of the CI
```

For one application, two model exports are enough, e.g. the export of the main branch kept as build artifact and
the one of the current build:

```bash
dddlens diff main-export/ target/dddlens/ --fail-on new-unassigned,new-errors
```
