package de.kimmlingen.dddlens.domain.export;

import de.kimmlingen.dddlens.domain.process.ProcessFacts;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * The parts of a model export beyond types, relations, findings and edges: the declared parts of the application with
 * the part of each type, the views of the use cases and the Maven modules. Each section is empty when the export does
 * not have it.
 *
 * @param partitionKind      kind of the parts ({@code area}, {@code subdomain}, {@code bounded-context}); {@code null}
 *                           without parts
 * @param partitions         declared parts in the order of the configuration
 * @param typeParts          part of each type by qualified name
 * @param useCases           views of the use cases
 * @param modules            Maven modules
 * @param moduleDependencies dependencies between the modules
 * @param diagrams           diagrams with their images
 * @param typePartBases      on what the part of each type rests, e.g. {@code PACKAGE} or {@code DERIVED}, by qualified
 *                           name
 * @param handoverPaths      paths of handovers over tables to the channels the application sends to
 * @param processes          the BPMN processes of the application with their bindings
 */
public record ExportedViews(String partitionKind, List<Partition> partitions, SortedMap<String, String> typeParts,
        List<UseCase> useCases, List<Module> modules, List<ModuleDependency> moduleDependencies,
        List<Diagram> diagrams, SortedMap<String, String> typePartBases, List<HandoverPath> handoverPaths,
        ProcessFacts processes) {

    /** An export without these sections. */
    public static final ExportedViews EMPTY = new ExportedViews(null, null, null, null, null, null, null, null);

    /**
     * A table between a use case that adds entries and one that reads them.
     *
     * @param table  name of the table
     * @param writer qualified name of the entry of the writing use case
     * @param reader qualified name of the entry of the reading use case
     */
    public record Handover(String table, String writer, String reader) {
    }

    /**
     * The handovers that lead to a channel.
     *
     * @param channel      name of the channel
     * @param sender       qualified name of the entry of the use case that sends
     * @param triggers     qualified names of the entries of the use cases the path starts at
     * @param handovers    the handovers, from the sender backwards
     * @param messageTypes qualified names of the types the writers serialise
     */
    public record HandoverPath(String channel, String sender, List<String> triggers, List<Handover> handovers,
            List<String> messageTypes) {

        /**
         * Copies the lists.
         *
         * @param channel      channel
         * @param sender       sender
         * @param triggers     triggers; {@code null} becomes empty
         * @param handovers    handovers; {@code null} becomes empty
         * @param messageTypes types; {@code null} becomes empty
         */
        public HandoverPath {
            triggers = triggers == null ? List.of() : List.copyOf(triggers);
            handovers = handovers == null ? List.of() : List.copyOf(handovers);
            messageTypes = messageTypes == null ? List.of() : List.copyOf(messageTypes);
        }
    }

    /**
     * Creates the sections without paths of handovers.
     *
     * @param partitionKind      kind or {@code null}
     * @param partitions         parts
     * @param typeParts          parts of the types
     * @param useCases           use cases
     * @param modules            modules
     * @param moduleDependencies dependencies
     * @param diagrams           diagrams with their images
     * @param typePartBases      bases of the parts of the types
     */
    public ExportedViews(final String partitionKind, final List<Partition> partitions,
            final SortedMap<String, String> typeParts, final List<UseCase> useCases, final List<Module> modules,
            final List<ModuleDependency> moduleDependencies, final List<Diagram> diagrams,
            final SortedMap<String, String> typePartBases) {
        this(partitionKind, partitions, typeParts, useCases, modules, moduleDependencies, diagrams, typePartBases,
            null, null);
    }

    /**
     * Returns these sections with the paths of handovers.
     *
     * @param paths the paths
     * @return the sections
     */
    public ExportedViews withHandoverPaths(final List<HandoverPath> paths) {
        return new ExportedViews(partitionKind, partitions, typeParts, useCases, modules, moduleDependencies, diagrams,
            typePartBases, paths, processes);
    }

    /**
     * Returns these sections with the processes of the application.
     *
     * @param facts the processes read back from the export
     * @return the sections
     */
    public ExportedViews withProcesses(final ProcessFacts facts) {
        return new ExportedViews(partitionKind, partitions, typeParts, useCases, modules, moduleDependencies, diagrams,
            typePartBases, handoverPaths, facts);
    }

    /**
     * Normalises the components.
     *
     * @param partitionKind      kind or {@code null}; blank becomes {@code null}
     * @param partitions         parts; {@code null} becomes empty
     * @param typeParts          parts of the types; {@code null} becomes empty
     * @param useCases           use cases; {@code null} becomes empty
     * @param modules            modules; {@code null} becomes empty
     * @param moduleDependencies dependencies; {@code null} becomes empty
     * @param diagrams           diagrams with their images; {@code null} becomes empty
     * @param typePartBases      bases of the parts of the types; {@code null} becomes empty
     * @param handoverPaths      paths of handovers; {@code null} becomes empty
     * @param processes          processes of the application; {@code null} becomes none
     */
    public ExportedViews {
        processes = processes == null ? ProcessFacts.NONE : processes;
        handoverPaths = handoverPaths == null ? List.of() : List.copyOf(handoverPaths);
        partitionKind = partitionKind == null || partitionKind.isBlank() ? null : partitionKind;
        partitions = partitions == null ? List.of() : List.copyOf(partitions);
        typeParts = typeParts == null ? new TreeMap<>() : new TreeMap<>(typeParts);
        useCases = useCases == null ? List.of() : List.copyOf(useCases);
        modules = modules == null ? List.of() : List.copyOf(modules);
        moduleDependencies = moduleDependencies == null ? List.of() : List.copyOf(moduleDependencies);
        diagrams = diagrams == null ? List.of() : List.copyOf(diagrams);
        typePartBases = typePartBases == null ? new TreeMap<>() : new TreeMap<>(typePartBases);
    }

    /**
     * Creates the sections without the bases of the parts.
     *
     * @param partitionKind      kind or {@code null}
     * @param partitions         parts
     * @param typeParts          parts of the types
     * @param useCases           use cases
     * @param modules            modules
     * @param moduleDependencies dependencies
     * @param diagrams           diagrams with their images
     */
    public ExportedViews(final String partitionKind, final List<Partition> partitions,
            final SortedMap<String, String> typeParts, final List<UseCase> useCases, final List<Module> modules,
            final List<ModuleDependency> moduleDependencies, final List<Diagram> diagrams) {
        this(partitionKind, partitions, typeParts, useCases, modules, moduleDependencies, diagrams, null, null, null);
    }

    /**
     * Returns these sections with the bases of the parts of the types.
     *
     * @param bases on what the part of each type rests, by qualified name
     * @return the sections
     */
    public ExportedViews withPartBases(final Map<String, String> bases) {
        return new ExportedViews(partitionKind, partitions, typeParts, useCases, modules, moduleDependencies, diagrams,
            new TreeMap<>(bases), handoverPaths, processes);
    }

    /**
     * Returns on what the part of a type rests.
     *
     * @param type qualified name
     * @return e.g. {@code CLASS}, {@code AGGREGATE}, {@code PACKAGE} or {@code DERIVED}; {@code null} if unknown
     */
    public String partBasisOf(final String type) {
        return typePartBases.get(type);
    }

    /**
     * Creates the sections without diagrams.
     *
     * @param partitionKind      kind or {@code null}
     * @param partitions         parts
     * @param typeParts          parts of the types
     * @param useCases           use cases
     * @param modules            modules
     * @param moduleDependencies dependencies
     */
    public ExportedViews(final String partitionKind, final List<Partition> partitions,
            final SortedMap<String, String> typeParts, final List<UseCase> useCases, final List<Module> modules,
            final List<ModuleDependency> moduleDependencies) {
        this(partitionKind, partitions, typeParts, useCases, modules, moduleDependencies, null);
    }

    /**
     * A diagram of the run with the images written of it, so that a reader finds the image of an element without
     * deriving file names.
     *
     * @param kind     kind of diagram, e.g. {@code DOMAIN_AGGREGATE}, {@code USE_CASE}, {@code SEQUENCE}
     * @param id       identifier, the base file name
     * @param title    title
     * @param subject  what it shows: the qualified name of the type it centres on, the name of the part for the
     *                 diagram of a part; {@code null} for overviews
     * @param nomnoml  image from nomnoml, relative to the output directory with {@code /}; {@code null} without
     * @param plantUml image from PlantUML, relative to the output directory with {@code /}; {@code null} without
     * @param types    qualified names of all types it centres on when there are several, e.g. the adapters of a group;
     *                 empty otherwise
     * @param implemented qualified names of the interfaces and ports the adapters of a diagram of adapters implement;
     *                 empty for other diagrams and for exports written before
     */
    public record Diagram(String kind, String id, String title, String subject, String nomnoml, String plantUml,
            List<String> types, List<String> implemented) {

        /**
         * Copies the types.
         *
         * @param kind     kind
         * @param id       identifier
         * @param title    title
         * @param subject  subject or {@code null}
         * @param nomnoml  image or {@code null}
         * @param plantUml image or {@code null}
         * @param types    types; {@code null} becomes empty
         * @param implemented interfaces and ports; {@code null} becomes empty
         */
        public Diagram {
            types = types == null ? List.of() : List.copyOf(types);
            implemented = implemented == null ? List.of() : List.copyOf(implemented);
        }

        /**
         * Creates a diagram without implemented interfaces.
         *
         * @param kind     kind
         * @param id       identifier
         * @param title    title
         * @param subject  subject or {@code null}
         * @param nomnoml  image or {@code null}
         * @param plantUml image or {@code null}
         * @param types    types; {@code null} becomes empty
         */
        public Diagram(final String kind, final String id, final String title, final String subject,
                final String nomnoml, final String plantUml, final List<String> types) {
            this(kind, id, title, subject, nomnoml, plantUml, types, null);
        }

        /**
         * Creates a diagram that centres on one type at most.
         *
         * @param kind     kind
         * @param id       identifier
         * @param title    title
         * @param subject  subject or {@code null}
         * @param nomnoml  image or {@code null}
         * @param plantUml image or {@code null}
         */
        public Diagram(final String kind, final String id, final String title, final String subject,
                final String nomnoml, final String plantUml) {
            this(kind, id, title, subject, nomnoml, plantUml, null, null);
        }

        /**
         * Tells whether the diagram centres on a type.
         *
         * @param type qualified name
         * @return {@code true} if it is its subject or one of its types
         */
        public boolean about(final String type) {
            return type.equals(subject) || types.contains(type);
        }

        /**
         * Tells whether the adapters a diagram of adapters shows implement an interface or port.
         *
         * @param type qualified name of the interface or port
         * @return {@code true} if one of them implements it
         */
        public boolean implementing(final String type) {
            return implemented.contains(type);
        }
    }

    /**
     * Returns the part of a type.
     *
     * @param type qualified name
     * @return the name of its part, {@code null} without one
     */
    public String partOf(final String type) {
        return typeParts.get(type);
    }

    /**
     * A declared part.
     *
     * @param name           name
     * @param abbreviation   abbreviation in diagrams; {@code null} if none
     * @param kind           {@code REGULAR} or {@code COMMON}
     * @param description    description; {@code null} if none
     * @param classification classification such as core or supporting; {@code null} if none
     * @param types          number of types of the part
     * @param uses           parts it uses, with the kind of relation and the number of uses
     */
    public record Partition(String name, String abbreviation, String kind, String description, String classification,
            int types, List<PartitionUse> uses) {

        /**
         * Validates and normalises the components.
         *
         * @param name           not blank
         * @param abbreviation   abbreviation or {@code null}
         * @param kind           kind; {@code null} becomes {@code REGULAR}
         * @param description    description or {@code null}
         * @param classification classification or {@code null}
         * @param types          number of types
         * @param uses           uses; {@code null} becomes empty
         */
        public Partition {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("name must not be blank");
            }
            kind = kind == null ? "REGULAR" : kind;
            uses = uses == null ? List.of() : List.copyOf(uses);
        }
    }

    /**
     * A part used by another one.
     *
     * @param upstream name of the used part
     * @param kind     kind of relation; {@code null} if not declared
     * @param declared {@code true} if declared in the configuration
     * @param evidence number of uses found in the code
     */
    public record PartitionUse(String upstream, String kind, boolean declared, int evidence) {

        /**
         * Validates the components.
         *
         * @param upstream not {@code null}
         * @param kind     kind or {@code null}
         * @param declared declared
         * @param evidence number of uses
         */
        public PartitionUse {
            Objects.requireNonNull(upstream, "upstream");
        }
    }

    /**
     * The view of one use case.
     *
     * @param entry         qualified name of the entry
     * @param entryKind     {@code USE_CASE}, {@code SERVICE} or {@code MESSAGE_RECEIVER}
     * @param channel       channel of a receiver of messages; {@code null} otherwise
     * @param operations    operations of the callers that start it
     * @param input         command or query; {@code null} if none
     * @param kind          {@code READ}, {@code WRITE} or {@code UNKNOWN}
     * @param participants  participants per layer
     * @param aggregates    touched aggregates
     * @param endpoints     tables, external systems and channels it reaches
     * @param openEnds      places where the chain ends
     * @param continuations use cases started in other applications
     * @param edges         calls between participants and to endpoints
     * @param steps         the calls that make the edges, with method and line
     */
    public record UseCase(String entry, String entryKind, String channel, List<String> operations, String input,
            String kind, List<Participant> participants, List<AggregateAccess> aggregates, List<Endpoint> endpoints,
            List<OpenEnd> openEnds, List<Continuation> continuations, List<Edge> edges, List<Step> steps) {

        /**
         * Validates and normalises the components.
         *
         * @param entry         not {@code null}
         * @param entryKind     kind; {@code null} becomes {@code USE_CASE}
         * @param channel       channel or {@code null}
         * @param operations    operations; {@code null} becomes empty
         * @param input         input or {@code null}
         * @param kind          kind; {@code null} becomes {@code UNKNOWN}
         * @param participants  participants; {@code null} becomes empty
         * @param aggregates    aggregates; {@code null} becomes empty
         * @param endpoints     endpoints; {@code null} becomes empty
         * @param openEnds      open ends; {@code null} becomes empty
         * @param continuations continuations; {@code null} becomes empty
         * @param edges         edges; {@code null} becomes empty, as in exports before they were written
         * @param steps         steps; {@code null} becomes empty
         */
        public UseCase {
            Objects.requireNonNull(entry, "entry");
            entryKind = entryKind == null ? "USE_CASE" : entryKind;
            operations = operations == null ? List.of() : List.copyOf(operations);
            kind = kind == null ? "UNKNOWN" : kind;
            participants = participants == null ? List.of() : List.copyOf(participants);
            aggregates = aggregates == null ? List.of() : List.copyOf(aggregates);
            endpoints = endpoints == null ? List.of() : List.copyOf(endpoints);
            openEnds = openEnds == null ? List.of() : List.copyOf(openEnds);
            continuations = continuations == null ? List.of() : List.copyOf(continuations);
            edges = edges == null ? List.of() : List.copyOf(edges);
            steps = steps == null ? List.of() : List.copyOf(steps);
        }

        /**
         * Creates the view of a use case without edges and steps.
         *
         * @param entry         not {@code null}
         * @param entryKind     kind or {@code null}
         * @param channel       channel or {@code null}
         * @param operations    operations or {@code null}
         * @param input         input or {@code null}
         * @param kind          kind or {@code null}
         * @param participants  participants or {@code null}
         * @param aggregates    aggregates or {@code null}
         * @param endpoints     endpoints or {@code null}
         * @param openEnds      open ends or {@code null}
         * @param continuations continuations or {@code null}
         */
        public UseCase(final String entry, final String entryKind, final String channel,
                final List<String> operations, final String input, final String kind,
                final List<Participant> participants, final List<AggregateAccess> aggregates,
                final List<Endpoint> endpoints, final List<OpenEnd> openEnds, final List<Continuation> continuations) {
            this(entry, entryKind, channel, operations, input, kind, participants, aggregates, endpoints, openEnds,
                continuations, null, null);
        }
    }

    /**
     * A call in a use case.
     *
     * @param from         qualified name of the caller
     * @param to           qualified name of the callee or id of an endpoint ({@code KIND:name})
     * @param viaInterface whether it reaches one of several implementations
     */
    public record Edge(String from, String to, boolean viaInterface) {

        /**
         * Validates the components.
         *
         * @param from         not {@code null}
         * @param to           not {@code null}
         * @param viaInterface through an interface
         */
        public Edge {
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(to, "to");
        }
    }

    /**
     * A call that makes an edge of a use case.
     *
     * @param from   qualified name of the calling type
     * @param method calling method
     * @param to     qualified name of the called type
     * @param called called method
     * @param line   source line of the call; {@code 0} if unknown
     */
    public record Step(String from, String method, String to, String called, int line) {

        /**
         * Validates the components.
         *
         * @param from   not {@code null}
         * @param method not {@code null}
         * @param to     not {@code null}
         * @param called not {@code null}
         * @param line   line; negative becomes {@code 0}
         */
        public Step {
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(method, "method");
            Objects.requireNonNull(to, "to");
            Objects.requireNonNull(called, "called");
            line = Math.max(0, line);
        }
    }

    /**
     * A participant of a use case.
     *
     * @param type  qualified name
     * @param layer layer of the view, e.g. {@code INBOUND_ADAPTER}, {@code APPLICATION}, {@code DOMAIN}
     * @param part  part of the type; {@code null} without parts
     * @param reach how it is reached, e.g. {@code DIRECT}
     */
    public record Participant(String type, String layer, String part, String reach) {

        /**
         * Validates the components.
         *
         * @param type  not {@code null}
         * @param layer not {@code null}
         * @param part  part or {@code null}
         * @param reach reach or {@code null}
         */
        public Participant {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(layer, "layer");
        }
    }

    /**
     * An aggregate touched by a use case.
     *
     * @param aggregate qualified name of the root
     * @param access    {@code READ} or {@code WRITE}
     */
    public record AggregateAccess(String aggregate, String access) {
    }

    /**
     * Something outside the application a use case reaches: a table, an external system or a channel.
     *
     * @param kind   kind, e.g. {@code TABLE}, {@code HTTP}, {@code CHANNEL}
     * @param name   name
     * @param detail detail such as an operation; {@code null} if none
     * @param access       kind of access, e.g. {@code READ}, {@code WRITE}, {@code SEND}
     * @param accessSource {@code configuration} if the access is set in the configuration; {@code null} if derived
     */
    public record Endpoint(String kind, String name, String detail, String access, String accessSource) {

        /**
         * Validates the components.
         *
         * @param kind         not {@code null}
         * @param name         not {@code null}
         * @param detail       detail or {@code null}
         * @param access       access or {@code null}
         * @param accessSource source of the access or {@code null}
         */
        public Endpoint {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(name, "name");
        }

        /**
         * Creates an endpoint whose access is derived.
         *
         * @param kind   not {@code null}
         * @param name   not {@code null}
         * @param detail detail or {@code null}
         * @param access access or {@code null}
         */
        public Endpoint(final String kind, final String name, final String detail, final String access) {
            this(kind, name, detail, access, null);
        }

        /**
         * Tells whether the access is set in the configuration.
         *
         * @return {@code true} for an access set in the configuration
         */
        public boolean configured() {
            return "configuration".equals(accessSource);
        }
    }

    /**
     * A place where the chain of a use case ends.
     *
     * @param at     qualified name of the type
     * @param reason why it ends there
     */
    public record OpenEnd(String at, String reason) {
    }

    /**
     * A use case continued in another application of the workspace.
     *
     * @param application name of the other application
     * @param via         client or channel it goes through
     * @param certainty   {@code CERTAIN}, {@code POSSIBLE} or {@code ASYNCHRONOUS}
     * @param useCases    entries of the use cases started there
     */
    public record Continuation(String application, String via, String certainty, List<String> useCases) {

        /**
         * Normalises the components.
         *
         * @param application name
         * @param via         via
         * @param certainty   certainty
         * @param useCases    entries; {@code null} becomes empty
         */
        public Continuation {
            useCases = useCases == null ? List.of() : List.copyOf(useCases);
        }
    }

    /**
     * A Maven module.
     *
     * @param name       name
     * @param coordinate {@code groupId:artifactId}
     * @param analysed   {@code true} if its classes were analysed
     * @param layer      layer of the module; {@code null} if not analysed
     * @param configured {@code true} if the layer is set in the configuration
     */
    public record Module(String name, String coordinate, boolean analysed, String layer, boolean configured) {
    }

    /**
     * A dependency between modules.
     *
     * @param from       depending module
     * @param to         module depended on
     * @param scope      Maven scope
     * @param assessment {@code OK}, {@code OUTWARD}, {@code ADAPTERS_COUPLED} or {@code NOT_ASSESSED}
     */
    public record ModuleDependency(String from, String to, String scope, String assessment) {
    }

    /**
     * Creates the sections from a map of type parts without copying it twice; for readers.
     *
     * @param partitionKind      kind or {@code null}
     * @param partitions         parts
     * @param typeParts          parts of the types
     * @param useCases           use cases
     * @param modules            modules
     * @param moduleDependencies dependencies
     * @return the sections
     */
    public static ExportedViews of(final String partitionKind, final List<Partition> partitions,
            final Map<String, String> typeParts, final List<UseCase> useCases, final List<Module> modules,
            final List<ModuleDependency> moduleDependencies) {
        return of(partitionKind, partitions, typeParts, useCases, modules, moduleDependencies, null);
    }

    /**
     * Creates the sections with the diagrams from a map of type parts; for readers.
     *
     * @param partitionKind      kind or {@code null}
     * @param partitions         parts
     * @param typeParts          parts of the types
     * @param useCases           use cases
     * @param modules            modules
     * @param moduleDependencies dependencies
     * @param diagrams           diagrams with their images
     * @return the sections
     */
    public static ExportedViews of(final String partitionKind, final List<Partition> partitions,
            final Map<String, String> typeParts, final List<UseCase> useCases, final List<Module> modules,
            final List<ModuleDependency> moduleDependencies, final List<Diagram> diagrams) {
        return new ExportedViews(partitionKind, partitions, typeParts == null ? null : new TreeMap<>(typeParts),
            useCases, modules, moduleDependencies, diagrams);
    }
}
