# Events and AsyncAPI

dddlens follows messages between applications: from the code that sends them, over the channel at the broker, to the
code or the external system that receives them. Where an AsyncAPI description exists, it is the contract that
connects both sides; without one, channels of the same name connect as before. This page describes what dddlens reads,
how it assigns channels, what it writes and where the recognition ends.

## Channels in the code

| Technology | Receiving | Sending |
|---|---|---|
| JMS (`java-jms`) | `@JmsListener`, message driven beans | `JmsTemplate`, `JMSContext`/`JMSProducer`, `MessageProducer` |
| Kafka (`java-kafka`) | `@KafkaListener` | `KafkaTemplate`, `Producer` |
| RabbitMQ (`java-rabbitmq`) | `@RabbitListener` | `RabbitTemplate`, `AmqpTemplate` |
| SmallRye Reactive Messaging (`java-smallrye`) | methods with `@Incoming` | methods with `@Outgoing`, a `@Channel` `Emitter` or `MutinyEmitter` |

A channel has a name, a technology, a direction, the class and method that use it, its target at the broker and the
types of its messages.

### Names from the configuration

The name of a target often comes from the configuration, not from a constant. dddlens follows a value of
`@ConfigProperty` (MicroProfile, field or constructor parameter) or Spring `@Value` through fields, parameters and local
variables of the class to the call that sends or creates the target (`createQueue`, `createTopic` …), and placeholders
`${key}` in listener annotations. The channel is then named after the **key**; the report gives its values per profile.

The values come from the configuration files of all modules of the application: `src/main/resources/application.
{properties,yaml,yml}` and `application-<profile>.*`, with Quarkus profile blocks `"%dev":` and Spring documents for a
profile. References `${other.key}` are resolved, environment variables stay as they are: `${SHIPMENTS_QUEUE}` is
shown as an environment variable, `${SHIPMENTS_QUEUE:shipments}` with its default. A key without a value in the files
is named as such. dddlens reads these files and never writes them.

The same resolution applies to every technology, also to the base address of HTTP clients, and to extensions through
the hook `configuredValue` ([extensions.md](extensions.md#a-technology-of-java)).

### Target, distribution and subscription

The target of a channel holds three things apart:

| Part | Meaning | Examples |
|---|---|---|
| Address | where senders put the messages | JMS queue or topic name, Artemis address, Kafka topic, RabbitMQ exchange |
| Distribution | to one receiver (`point-to-point`) or to every subscription (`publish-subscribe`), per profile | Artemis `ANYCAST` / `MULTICAST`, JMS queue / topic |
| Subscription | the queue a receiver reads through | Artemis `address::queue`, a consumer group |

JMS takes the distribution from the kind of the target that is created (`createQueue`, `createTopic`, `ActiveMQQueue`,
`ActiveMQTopic`). If the code creates one or the other depending on a field compared with an enum constant (`routing ==
Routing.MULTICAST ? createTopic(address) : createQueue(address)`) and the field comes from the configuration, the
distribution is read per profile from that key. A receiver of `address::queue` reads the address through the queue.

### SmallRye Reactive Messaging

The name of a channel is its logical name from `@Incoming`, `@Outgoing` or `@Channel`. Its address comes from
`mp.messaging.<incoming|outgoing>.<name>.address` (also `topic`, `queue`, `destination`) and defaults to the logical
name; the technology is the connector (`smallrye-kafka` → `kafka`, `smallrye-amqp` → `amqp`). A method with
`@Incoming` and `@Outgoing` receives and sends. A logical name used in both directions without a connector in either
connects methods inside the application and is no channel to the outside. The message type is the parameter or the
result, also inside `Message`, `Multi`, `Uni`, `CompletionStage` and `Publisher`.

### Message types

The types of the messages of a channel are the own types handed to the sending call, also when they are serialised
just before (Jackson `writeValueAsString`, Gson `toJson`, JSON-B `toJson`), and the parameter of a receiving method.

## AsyncAPI as contract

The shipped extension `api-asyncapi` reads AsyncAPI 3.x and 2.x (from 2.0) as YAML or JSON, from a file, from a jar
(`META-INF/asyncapi.yaml` or `.json`) or a URL, bundled or with `$ref` to further files relative to the source. Both
versions give the same model: channels with address or address template, title and description, operations with
their direction from the view of the described application (2.x `publish`/`subscribe` is turned around) and messages
with title and the names of their payload and header schemas. A version dddlens does not read is a finding
(`DDDLENS-138`), a `$ref` it cannot follow as well (`DDDLENS-139`); the rest of the contract is kept.

A contract channel is named `<title of the description>#<channel>`, e.g. `Stock events#stock.events`. In 2.x the
name of a channel is its address.

### Naming the contracts

```yaml
# dddlens-workspace.yaml
applications:
  - name: stock
    directory: ../stock
    apis:                                   # OpenAPI and AsyncAPI, recognised by their content
      - contracts/asyncapi.yaml             # file, relative to the workspace file
      - artifact: com.example:stock-events-api:1.2.0   # jar with META-INF/asyncapi.yaml
    channels:                               # only where the assignment below does not decide
      - { key: stock.events.address, contract: stockEvents }
```

`dddlens analyze` and the wizard of the web UI propose the AsyncAPI descriptions they find in the project and in jars
among its dependencies, unless the workspace names them already.

### Assigning channels

dddlens assigns each channel of the code to a contract channel, in this order; the first that decides wins:

1. **Workspace:** `channels` of the application names the key or the name of the channel and the contract channel
   (`contract`, with several descriptions `title#channel`).
2. **Message type:** the message types of the channel are messages of exactly one contract channel. Names are compared
   without case and without the endings `Dto`, `Event`, `Message` and `Payload` (`OrderPlacedDto` ↔ `OrderPlaced`).
3. **Address:** a value of the key or the constant name equals the address of exactly one contract channel or matches
   its template, parameters standing for one segment (`orders.{region}` matches `orders.eu`). A subscription
   (`address::queue`) is not part of the address.

The report and the export name the basis of each assignment (`workspace`, `message-type`, `address`). A channel that
fits several contract channels is assigned to none (`channel-ambiguous`) and gets a proposal; _Fix …_ in the web UI
writes the chosen assignment into the workspace file.

### External systems

An external system without code takes part through the contract channels it receives from or sends to:

```yaml
externalSystems:
  - name: warehouse
    kind: partner
    receives:
      - { contract: stockEvents }                            # reads the address itself
      - { contract: priceEvents, subscription: warehouse }   # through a queue of its own
    sends:
      - { contract: deliveryEvents }
```

## System overview

Applications and external systems that send to and receive from one contract channel are connected over it,
labelled with its title; the receiver's subscription is named at the edge. Channels without a contract connect by
equal names as before, also names reached through the values of the configuration. `channelRelations` in
`system.json` carry `contractChannel`, `subscription` and the `basis` (`code-name`, `configuration`, `contract`,
`workspace`).

Findings of the system:

| Category | Severity | When |
|---|---|---|
| `contract-channel-unused` | info | a channel of a contract is used by nobody |
| `channel-without-contract` | info | a channel of an application with contracts belongs to none, or the workspace assigns it to a channel the contracts do not have |
| `channel-ambiguous` | warning | a channel fits several contract channels |
| `message-type-unmatched` | warning | a type sent or received is no message of the assigned contract channel |
| `contract-message-unused` | info | a message of a contract is sent or received by nobody |
| `channel-without-receiver` | info | messages go to a contract channel nobody receives from |
| `distribution-incompatible` | warning | sender and receiver expect different distributions in a profile, e.g. the sender hands each message to one receiver while the receiver reads through a subscription of its own |
| `shared-point-to-point` | warning | several receivers read one point-to-point address; each gets only part of the messages |

## Handovers over tables

Not every use case that sends a message is the one that caused it. With an outbox, use case A writes an entry into a
table, use case B reads it later and sends the message. dddlens finds such **handovers** and chains them into a
**path** that ends at a channel; the first use cases of the path, not reached by a handover themselves, are the
**triggers** of the channel.

A table is a handover from A to B when

- A adds entries to it,
- B reads entries and consumes them (deletes or marks them),
- B writes on, into a further table or to a channel, and
- the table does not belong to an aggregate B writes: such a table holds the state of the aggregate, not a queue.

What a use case does with a table comes from the names of the port methods it calls (`uses` in the export):

| Use | Method names starting with |
|---|---|
| `INSERTS` | `create`, `insert`, `append`, `add`, `save`, `persist`, `store`, `put`, `write`, `publish`, `enqueue`, `push`, `offer`, `submit`, `record`, `register`, `schedule` |
| `READS_ENTRIES` | `find`, `load`, `get`, `read`, `fetch`, `list`, `poll`, `take`, `peek`, `next`, `select`, `query`, `stream`, `search`, `lookup` |
| `CONSUMES` | `delete`, `remove`, `mark`, `purge`, `ack`, `acknowledge`, `complete`, `finish`, `clear`, `update`, `set`, `consume`, `poll`, `take`, `archive`, `release` |

The detection is the convention `handovers` ([configuration.md](configuration.md#conventions)); per table it can be
switched on or off:

```yaml
# dddlens.yaml
conventions:
  handovers: true                   # default; false switches the detection off
tables:
  event_outbox: { handover: true }  # always a handover when one use case writes it and another reads it
  customer:     { handover: false } # never
```

Switched on for a table, it counts whenever one use case writes it and another reads it, regardless of the aggregate
and of consuming. A path that returns to a use case already on it ends there and is reported (`DDDLENS-137`).

The report has a section _Handover paths_, the use case view shows the path to the channel and from the trigger, the
diagram of a contract channel draws the triggers, and `model.json` has `handoverPaths`.

### Limits

- Only tables reached through a port of the application count. Tables a framework fills by itself (e.g. the outbox
  table of a messaging library, the tables of a scheduler) have no port and stay out of the paths.
- The use comes from method names only. A method `process()` tells nothing; `tables.<name>.handover: true` then
  decides.
- A use case that both writes and reads one table is no handover to itself.

## Outputs

| Output | What it shows |
|---|---|
| Report of the application | section _Channels_: channel, technology, direction, class and method, key, values per profile, target, distribution, basis; unnamed channels under _Open_; section _Handover paths_ |
| Adapter diagrams | channel nodes with contract channel and message types |
| Report and diagrams of the system | edges over contract channels with the subscription of the receiver; per contract channel a diagram `contract-channel-<name>` (use cases over the tables of the handover paths → senders with their adapters and distribution → channel with address and messages → receivers with their adapters and queues) in PlantUML and nomnoml; the web UI draws the same |
| `system.json` | `contractChannels` (description, address, messages, operations, assigned channels, `drawing` with what the diagram shows), per participant its `channels` with `configKey`, `values`, `destination`, `contractChannel` and `basis`, `channelRelations` with `subscription` and `basis` ([model-export.md](model-export.md)) |
| `model.json` | `uses` at the table accesses of the use cases, `handoverPaths` |
| Web UI | contract channels of the workspace, a page per contract channel with its drawing, the channels of an application with _Assign_, connections over channels in the drawing of the system, search for contract channels and messages ([ui.md](ui.md)) |

Projects without AsyncAPI and without configuration keys get the same outputs as before, apart from channels that
now have a name.
