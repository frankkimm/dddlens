# Probes of the web UI

Playwright probes against the packaged jar (`playwright.config.ts`). Each stage is a folder with its spec files; the
servers they use are started by `serve.mjs`, one mode per port.

| Stage | Probes |
|---|---|
| `stage-1` | exploring, accessibility (WCAG 2.1 AA, light and dark) |
| `stage-2` | access, corrections |
| `stage-3` | modules, rules |
| `stage-4` | runs |
| `stage-5` | history |
| `stage-6` | wizard |
| `stage-7` | files and comparison of states |
| `stage-8` | frontends |
| `stage-9` | contract channels (AsyncAPI) |
| `stage-10` | BPMN processes: list, process page with drawing, selection, step page, versions, process map, search, model source |
| `stage-11` | operations view (0.3.0) |
| `stage-12` | specifications as contracts, systems of the boxes: outline, legend, frontend (0.4.0) |

| Server (`serve.mjs` mode) | Port |
|---|---|
| `empty` | 8699 |
| `workspace` (the `baseURL` of the probes) | 8698 |
| `edit` | 8697 |
| `history` | 8696 |
| `wizard` | 8695 |
| `frontend` | 8694 |
| `events` | 8693 |
| `processes` (stage 10) | 8692 |
| `deployment` (stage 11) | 8691 |
| `deployment-missing` (stage 11) | 8690 |
| `deployment-many` (stage 11) | 8700 |
| `system` (stage 12) | 8689 |

A new stage takes the next number; a new server takes the next free port below the last one, so that stages added
side by side do not collide.

## Navigation

The side navigation lists the system, the applications and frontends, then the tools. The views of the system added
in 0.3.0 get a group of their own between the frontends and the tools, in this order:

1. Processes (process map of the system), shown only when the system has processes.
2. Operations (environment matrix), shown only when the workspace names deployments.

The group heading shows only when at least one of its entries does; without such data the navigation stays as before.
