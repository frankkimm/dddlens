# Use case views

For every use case dddlens draws one view of everything it touches: from the controllers calling it, through use
case, implementation, services and aggregates, to the outbound ports, their adapters and the tables, the database,
the external systems and the channels it finally reaches. The views are on by default; `diagrams.useCases: false`
switches them off (then all outputs are as without them).

## What a view contains

| Layer (left to right) | Participants |
|---|---|
| Callers | inbound adapters calling the use case, e.g. controllers, with the operations that do so |
| Use case | the use case interface |
| Application | implementations and application services |
| Domain | aggregates, entities and domain services, each with the access the use case has (R, W) |
| Outbound ports | ports and repositories called |
| Outbound adapters | the adapters implementing them |
| Persistence | repositories of a persistence technology called by the adapters |
| Endpoints | tables (R, W), a database whose tables are unknown, external systems, channels |

Entries are the same use cases as for the sequence diagrams (use case interfaces, without them application service
classes, plus `sequenceEntryPoints`) and the receivers of messages (listeners of a named channel). Only what is
reachable through calls appears; values, identities, enums, commands, queries and events are left out, as in the
sequence diagrams. A call through an interface with several implementations reaches all of them (dashed).

In a partitioned application (bounded contexts, subdomains or areas) the participants of a layer stand in a frame per
part; the report marks use cases touching several parts.

Nothing is invented. Where the chain cannot be followed the view shows an open end, and the report lists it as hint
`DDDLENS-117`: a port without adapter, a use case without implementation, a use case no inbound adapter calls.

These do not end a chain:

- **Types without role** in scope (mappers, validators, builders, state of a run): the chain runs through them and their
  calls count; the helper itself is not drawn.
- **Callbacks**: an interface without role that no class implements (passed as lambda, e.g. a progress listener).
- **Implementations through an interface in between**: a port implemented by an adapter via an extension interface
  (`interface PageExtension extends PagePort`) has that adapter.
- **Use cases called inside**: a use case that an application or domain service of the application calls (one handler
  hands a decision on to another) is not left without caller.

An inbound adapter calls a use case also when it holds it indirectly: through a field typed with a type argument
(`Supplier<LoadViewUseCase>`) or through a bundle, a type without role whose public methods without parameters return
use cases (`UiUseCases.loadView()`); only the methods the adapter actually calls count.

The work of an adapter is read per method from its code: which repository, client or channel the method of a port
reaches, and which use case an operation of a controller calls.

## Reading or writing use cases

A use case reads when one of its methods takes a query (`query: true`) or when it or its implementation has the role
`QUERY_HANDLER`. Otherwise its chain decides: it reads when it reaches at least one reading and no writing access, so a
use case `execute(String id)` that only finds is reading. Accesses are

- tables and a database with their access (a setting of the configuration, see below, before the names),
- calls of outbound ports by the names of their methods when their adapter shows nothing: `find`, `get`, `load`,
  `exists`, `count`, `is…` and the like read, the writing names below write, other names (`process`, `notify`)
  tell nothing,
- calls of other systems by their HTTP method: `GET`, `HEAD` and `OPTIONS` read, `POST`, `PUT`, `PATCH` and
  `DELETE` write,
- messages sent to a channel, which write.

The accesses of a use case it calls count as its own. A use case that reaches no access at all writes, as nothing
shows that it only reads. A use case with a query or as query handler that reaches a writing access stays reading;
hint `DDDLENS-133` names the contradiction. The kind is the same in view, report, model export, architecture page,
web UI and for the sequence diagrams, which draw only writing use cases unless `allUseCases: true`. With the views
switched off only query and query handler decide.

## Reading or writing a table

Whether a method reads or writes a table is derived from the names of the methods of port and adapter: `save`,
`update`, `delete`, `upsert`, `sync`, `executeBatch` and the like write, everything else reads; calls that only build
a query (`createQuery`, `getReference`) take the access of the method of the port. A method with an untypical name
(`process`, `handle`, `apply`) can be set in the configuration instead:

```yaml
diagrams:
  useCases:
    access:
      - { method: application.port.out.OrderPort.process, access: write }
      - { method: application.port.out.OrderRepository.save, tables: { audit: none, customers: read } }
```

- `method` is a method of a port, `Type.method`, with the type relative to `basePackage` or qualified; overloads count
  together. The setting holds for every adapter implementing the method.
- `access` is `read`, `write` or `none` and holds for all tables the method reaches; `tables` sets single tables and
  takes precedence. `none` leaves the table out for this method in all outputs, e.g. a table of a library the method
  only touches technically.
- A table set in the configuration is marked in report and diagram as `(W, set)` (in German `(W, festgelegt)`) and
  in the model export with `accessSource: configuration`. Without settings all outputs stay as they are.
- Settings without effect are reported: `DDDLENS-131` for a method no port has, `DDDLENS-132` for a table the method
  does not reach.

In the web UI, *Fix …* at a table of a use case sets the same ([ui.md](ui.md)).

## Across applications

In a workspace run the views continue into the other analysed applications, through the relations of the system
overview ([workspace.md](workspace.md)):

- a client calling REST operations of another application continues with the use cases behind these operations
  (certain), or, where the operations cannot be assigned, with the use cases of the offering adapter (possible,
  dashed);
- a named channel continues with its receivers there (asynchronous, dashed, labelled with the channel).

A continued use case is shown compactly: in a frame of the other application its name, its aggregates with access
and its endpoints. Its inner participants are in its own view. `system.useCaseDepth` in the workspace file sets how
many applications deep the views continue (default 3, 0 for not at all); cycles end. A run of selected applications
does not continue.

## Outputs

- one diagram per use case in `use-cases/use-case-<name>` (`legacy-de`: `anwendungsfaelle/anwendungsfall-<name>`), in
  all formats of the output, with images if `svg` is set; two use cases with the same simple name get the last
  package segment in front;
- a section *Use cases* in the assignment report: one row per use case and the use cases per table, external system
  and channel;
- a section `useCases` in the model export ([model-export.md](model-export.md)).

## Settings

```yaml
diagrams:
  useCases: true                 # default; false switches the views off
  # useCases:
  #   select: all                # all | writing
  #   include: [application.port.in.PlaceOrderUseCase]   # only these
  #   exclude: []
  #   maxParticipantsPerLayer: 15  # above, a layer of the diagram shows the first ones and "+ n more"
  #   access:                    # access of port methods to tables, see above
  #     - { method: application.port.out.OrderPort.process, access: write }
display:
  useCases: { legend: true, origin: both }
```

Workspace file: `system: { useCaseDepth: 3 }`.
