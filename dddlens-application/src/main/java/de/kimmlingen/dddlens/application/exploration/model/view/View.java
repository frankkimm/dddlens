package de.kimmlingen.dddlens.application.exploration.model.view;

import de.kimmlingen.dddlens.domain.api.PrefixMapping;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;

/**
 * A view of the web UI: everything one page shows, assembled by the application so that the browser only displays it.
 */
public sealed interface View permits View.Status, View.System, View.Application, View.Types, View.Part,
        View.UseCase, View.Type, View.Reach, View.Interface, View.Search, View.FixOptions, View.AccessOptions,
        View.Analysis,
        View.Configuration, View.EffectiveConfiguration, View.Settings, View.PendingChanges,
        View.History, View.Comparison, View.CodeChanges, View.CodeDiff, View.Frontend, View.Route,
        View.OperationDetail, View.Specification, View.FrontendElement, View.Channels, View.ContractChannels,
        View.ContractChannel, View.Processes, View.ProcessDetail, View.ProcessModelText,
        View.ProcessStep, View.Performers, View.ProcessMap, DeploymentView {

    /**
     * The contract channels of the workspace.
     *
     * @param channels one row per contract channel
     */
    record ContractChannels(List<ContractChannelRow> channels) implements View {
    }

    /**
     * A contract channel in a list.
     *
     * @param key       {@code specification#channel}
     * @param title     its title, else its name
     * @param address   its address or template; {@code null} if none
     * @param messages  the number of its messages
     * @param senders   the participants sending to it
     * @param receivers the participants receiving from it
     */
    record ContractChannelRow(String key, String title, String address, int messages, List<ElementRef> senders,
            List<ElementRef> receivers) {
    }

    /**
     * One contract channel: description, address, messages, senders and receivers with queue and distribution, and
     * the findings concerning it.
     *
     * @param key         {@code specification#channel}
     * @param title       its title, else its name
     * @param description its description; {@code null} if none
     * @param address     its address or template; {@code null} if none
     * @param messages    its messages
     * @param operations  the operations on it
     * @param senders     the sending ends
     * @param receivers   the receiving ends
     * @param findings    the findings concerning it
     * @param ways        the paths of handovers over tables that lead to its sending ends
     * @param files       the images of its diagram
     * @param nodes       the boxes of its drawing: the sending adapters, the channel and the receiving adapters
     * @param edges       the lines of its drawing
     */
    record ContractChannel(String key, String title, String description, String address, List<String> messages,
            List<String> operations, List<ChannelEnd> senders, List<ChannelEnd> receivers,
            List<String> findings, List<HandoverWay> ways, List<ApplicationCard.FileLink> files, List<Node> nodes,
            List<Edge> edges) implements View {
    }

    /**
     * The handovers over tables that lead to a sending use case: who starts it and what passes where.
     *
     * @param application  the application of the use cases
     * @param channel      the channel the sender writes to
     * @param sender       the use case that sends
     * @param triggers     the use cases the path starts at; empty if it only runs in a circle
     * @param handovers    the handovers, from the triggers to the sender
     * @param messageTypes the types the writers serialise
     */
    record HandoverWay(ElementRef application, ElementRef channel, ElementRef sender, List<ElementRef> triggers,
            List<HandoverStep> handovers, List<ElementRef> messageTypes) {
    }

    /**
     * One table between two use cases.
     *
     * @param table  the table
     * @param writer the use case that adds the entries
     * @param reader the use case that reads them and writes on
     */
    record HandoverStep(ElementRef table, ElementRef writer, ElementRef reader) {
    }

    /**
     * One end of a contract channel.
     *
     * @param participant  the application or external system
     * @param channel      the channel in its code, or the contract channel for an external system
     * @param detail       the distribution of a sender per profile, or the queue of a receiver; {@code null} if none
     * @param basis        what the assignment rests on, e.g. {@code address} or {@code workspace}
     * @param adapter      the class that sends or receives on the channel; {@code null} for an external system or
     *                     when it is not in the model
     * @param environments the value of the key of the channel per environment as {@code environment: value}, from
     *                     the deliveries; empty without them
     */
    record ChannelEnd(ElementRef participant, ElementRef channel, String detail, String basis, ElementRef adapter,
            List<String> environments) {
    }

    /**
     * Whether a workspace is open and how its applications stand; the start page uses it.
     *
     * @param open         {@code true} if a workspace is open
     * @param name         name of the workspace; {@code null} if none is open
     * @param file         path of the workspace file; {@code null} if none is open
     * @param applications the applications
     * @param outputs      the absolute folders a run writes to and whose files the web UI may show, the folder of the
     *                     workspace file first; empty if none is open
     * @param frontends    the names of the frontends of the workspace, in the order of the file
     */
    record Status(boolean open, String name, String file, List<ApplicationCard> applications, List<String> outputs,
            List<String> frontends) implements View {

        /**
         * Copies the folders.
         *
         * @param open         {@code true} if a workspace is open
         * @param name         name of the workspace; {@code null} if none is open
         * @param file         path of the workspace file; {@code null} if none is open
         * @param applications the applications
         * @param outputs      the folders whose files may be shown; {@code null} for none
         * @param frontends    the frontends; {@code null} for none
         */
        public Status {
            outputs = outputs == null ? List.of() : List.copyOf(outputs);
            frontends = frontends == null ? List.of() : List.copyOf(frontends);
        }

        /**
         * A state without frontends.
         *
         * @param open         {@code true} if a workspace is open
         * @param name         name of the workspace; {@code null} if none is open
         * @param file         path of the workspace file; {@code null} if none is open
         * @param applications the applications
         * @param outputs      the folders whose files may be shown; {@code null} for none
         */
        public Status(final boolean open, final String name, final String file,
                final List<ApplicationCard> applications, final List<String> outputs) {
            this(open, name, file, applications, outputs, List.of());
        }
    }

    /**
     * The system: applications, external systems and the relations between them.
     *
     * @param name         name of the workspace
     * @param callers      external participants that only call into the workspace, e.g. a front end
     * @param applications the applications
     * @param externals    external systems the applications use
     * @param relations    relations with their source
     * @param nodes        boxes of the drawn system: callers, applications, external systems
     * @param edges        dependencies between the boxes, from the user to the used one, labelled with the kind of
     *                     the relation between the contexts
     * @param files        image and page of the system overview
     * @param specifications the descriptions of interfaces the frontends read
     * @param outdated     why the overview shown is outdated: the cause of the failure of the last run of all
     *                     applications, which could not make a new one; {@code null} if it is current
     * @param findings     the findings of the system overview in its order, except those about deliveries and
     *                     catalogue
     * @param deliveryFindings the findings about deliveries and catalogue, which the operations view shows as well
     * @param systems      the legend of the drawing: the systems its boxes belong to, each with its color; empty if
     *                     no box belongs to a system
     */
    record System(String name, List<ExternalRow> callers, List<ApplicationCard> applications,
            List<ExternalRow> externals, List<RelationRow> relations, List<Node> nodes, List<Edge> edges,
            List<ApplicationCard.FileLink> files, List<SpecificationRow> specifications, String outdated,
            List<SystemFindingRow> findings, List<SystemFindingRow> deliveryFindings,
            List<SystemLegendRow> systems) implements View {

        /**
         * Creates the system whose boxes belong to no system.
         *
         * @param name             name of the workspace
         * @param callers          external participants that only call into the workspace
         * @param applications     the applications
         * @param externals        external systems the applications use
         * @param relations        relations with their source
         * @param nodes            boxes of the drawn system
         * @param edges            dependencies between the boxes
         * @param files            image and page of the system overview
         * @param specifications   the descriptions of interfaces the frontends read
         * @param outdated         why the overview shown is outdated; {@code null} if it is current
         * @param findings         the findings of the system overview
         * @param deliveryFindings the findings about deliveries and catalogue
         */
        public System(final String name, final List<ExternalRow> callers, final List<ApplicationCard> applications,
                final List<ExternalRow> externals, final List<RelationRow> relations, final List<Node> nodes,
                final List<Edge> edges, final List<ApplicationCard.FileLink> files,
                final List<SpecificationRow> specifications, final String outdated,
                final List<SystemFindingRow> findings, final List<SystemFindingRow> deliveryFindings) {
            this(name, callers, applications, externals, relations, nodes, edges, files, specifications, outdated,
                findings, deliveryFindings, List.of());
        }

        /**
         * Creates the system without findings.
         *
         * @param name           name of the workspace
         * @param callers        external participants that only call into the workspace
         * @param applications   the applications
         * @param externals      external systems the applications use
         * @param relations      relations with their source
         * @param nodes          boxes of the drawn system
         * @param edges          dependencies between the boxes
         * @param files          image and page of the system overview
         * @param specifications the descriptions of interfaces the frontends read
         * @param outdated       why the overview shown is outdated; {@code null} if it is current
         */
        public System(final String name, final List<ExternalRow> callers, final List<ApplicationCard> applications,
                final List<ExternalRow> externals, final List<RelationRow> relations, final List<Node> nodes,
                final List<Edge> edges, final List<ApplicationCard.FileLink> files,
                final List<SpecificationRow> specifications, final String outdated) {
            this(name, callers, applications, externals, relations, nodes, edges, files, specifications, outdated,
                List.of(), List.of());
        }

        /**
         * Creates the system with a current overview.
         *
         * @param name           name of the workspace
         * @param callers        external participants that only call into the workspace
         * @param applications   the applications
         * @param externals      external systems the applications use
         * @param relations      relations with their source
         * @param nodes          boxes of the drawn system
         * @param edges          dependencies between the boxes
         * @param files          image and page of the system overview
         * @param specifications the descriptions of interfaces the frontends read
         */
        public System(final String name, final List<ExternalRow> callers, final List<ApplicationCard> applications,
                final List<ExternalRow> externals, final List<RelationRow> relations, final List<Node> nodes,
                final List<Edge> edges, final List<ApplicationCard.FileLink> files,
                final List<SpecificationRow> specifications) {
            this(name, callers, applications, externals, relations, nodes, edges, files, specifications, null);
        }
    }

    /**
     * A finding of the system overview, with the same columns as the page of the overview.
     *
     * @param severity    {@code error}, {@code warning} or {@code info}
     * @param category    category, e.g. {@code ambiguous-client}
     * @param participant the application or external system concerned; {@code null} if none
     * @param subject     what the finding is about
     * @param message     the message
     */
    record SystemFindingRow(String severity, String category, ElementRef participant, String subject,
            String message) {
    }

    /**
     * An external participant of the system.
     *
     * @param ref         the participant
     * @param description description; {@code null} if none
     * @param planned     {@code true} if not yet connected
     */
    record ExternalRow(ElementRef ref, String description, boolean planned) {
    }

    /**
     * A relation in the system.
     *
     * @param from   calling participant
     * @param to     called participant
     * @param via    interface or channel; {@code null} if unknown
     * @param source where it comes from, e.g. {@code declared} or {@code found}
     * @param contractChannel the contract channel a connection over a channel rests on, by its title; {@code null}
     *                        for an interface or a channel without contract
     * @param specification the specification of HTTP operations a relation over an interface uses; {@code null} if
     *                      none
     */
    record RelationRow(ElementRef from, ElementRef to, String via, String source, ElementRef contractChannel,
            ElementRef specification) {

        /**
         * Creates a relation over an interface.
         *
         * @param from   calling participant
         * @param to     called participant
         * @param via    interface; {@code null} if unknown
         * @param source origin
         */
        public RelationRow(final ElementRef from, final ElementRef to, final String via, final String source) {
            this(from, to, via, source, null, null);
        }

        /**
         * Creates a relation over a channel.
         *
         * @param from            calling participant
         * @param to              called participant
         * @param via             channel
         * @param source          origin
         * @param contractChannel the contract channel; {@code null} if none
         */
        public RelationRow(final ElementRef from, final ElementRef to, final String via, final String source,
                final ElementRef contractChannel) {
            this(from, to, via, source, contractChannel, null);
        }
    }

    /**
     * One application with everything it consists of.
     *
     * @param card       the application
     * @param aggregates the aggregates with their members
     * @param aggregateNodes boxes of the drawn aggregates: one group per aggregate with its root and members
     * @param aggregateEdges lines from a root to its members and references between aggregates
     * @param parts      declared parts
     * @param modules    Maven modules with their layer
     * @param useCases   use cases
     * @param interfaces offered and used interfaces
     * @param tables     tables
     * @param findings   findings of the application
     * @param files      pages and report of the last full run
     * @param specifications the descriptions of interfaces the frontends read that belong to the application
     */
    record Application(ApplicationCard card, List<AggregateRow> aggregates, List<Node> aggregateNodes,
            List<Edge> aggregateEdges, List<PartRow> parts, List<ModuleRow> modules, List<UseCaseRow> useCases,
            List<InterfaceRow> interfaces, List<TableRow> tables, List<ApplicationCard.Finding> findings,
            List<ApplicationCard.FileLink> files, List<SpecificationRow> specifications) implements View {
    }

    /**
     * An aggregate in a list.
     *
     * @param ref        its root
     * @param part       its part; {@code null} without parts
     * @param repository the repository managing it; {@code null} if none is known
     * @param writing    number of use cases changing it
     * @param reading    number of use cases only reading it
     * @param members    the types it consists of, in the order they are reached from the root
     */
    record AggregateRow(ElementRef ref, ElementRef part, ElementRef repository, int writing, int reading,
            List<AggregateMember> members) {
    }

    /**
     * A type an aggregate consists of.
     *
     * @param ref      the type
     * @param role     its role; {@code null} without role
     * @param relation how it belongs to the aggregate: {@code CONTAINS} or {@code IDENTIFIED_BY}
     * @param of       the type of the aggregate that holds it, the root or another member
     */
    record AggregateMember(ElementRef ref, String role, String relation, ElementRef of) {
    }

    /**
     * A part in a list.
     *
     * @param ref            the part
     * @param kind           {@code REGULAR} or {@code COMMON}
     * @param classification classification; {@code null} if none
     * @param types          number of types
     * @param useCases       number of use cases touching it
     */
    record PartRow(ElementRef ref, String kind, String classification, int types, int useCases) {
    }

    /**
     * A module in a list.
     *
     * @param name     name
     * @param layer    layer; {@code null} if not analysed
     * @param analysed {@code true} if its classes were analysed
     */
    record ModuleRow(String name, String layer, boolean analysed) {
    }

    /**
     * A use case in a list.
     *
     * @param ref      the use case
     * @param part     its part; {@code null} without parts
     * @param kind     {@code READ}, {@code WRITE} or {@code UNKNOWN}
     * @param callers  who starts it, e.g. {@code POST /orders} or another application
     * @param openEnds number of open ends
     */
    record UseCaseRow(ElementRef ref, ElementRef part, String kind, List<String> callers, int openEnds) {
    }

    /**
     * An interface in a list.
     *
     * @param ref       the interface
     * @param offered   {@code true} if the application offers it, {@code false} if it uses it
     * @param other     the other side: application or external system; {@code null} if unknown
     * @param endpoints number of operations
     */
    record InterfaceRow(ElementRef ref, boolean offered, ElementRef other, int endpoints) {
    }

    /**
     * A table in a list.
     *
     * @param ref      the table
     * @param useCases number of use cases of all applications that reach it
     */
    record TableRow(ElementRef ref, int useCases) {
    }

    /**
     * The types of an application with the filters applied.
     *
     * @param application the application
     * @param total       number of types without filters
     * @param rows        the types that pass the filters, sorted by simple name
     * @param roles       roles present, for the filter
     * @param sources     kinds of sources present, for the filter
     * @param layers      layers present, for the filter
     * @param parts       parts present, for the filter
     */
    record Types(ElementRef application, int total, List<TypeRow> rows, List<String> roles, List<String> sources,
            List<String> layers, List<String> parts) implements View {
    }

    /**
     * A type in the list.
     *
     * @param ref    the type
     * @param roles  its roles, empty without role
     * @param source kind of source of its first role; {@code null} without role
     * @param layer  layer; {@code null} if none
     * @param module module; {@code null} if unknown
     * @param part   part; {@code null} without one
     */
    record TypeRow(ElementRef ref, List<String> roles, String source, String layer, String module, String part) {
    }

    /**
     * A part with its types arranged for drawing.
     *
     * @param ref            the part
     * @param kind           {@code REGULAR} or {@code COMMON}
     * @param classification classification; {@code null} if none
     * @param description    description; {@code null} if none
     * @param nodes          boxes to draw
     * @param edges          lines between the boxes
     * @param uses           parts it uses
     * @param usedBy         parts using it
     * @param useCases       use cases touching it
     * @param files          image of the part
     */
    record Part(ElementRef ref, String kind, String classification, String description, List<Node> nodes,
            List<Edge> edges, List<PartUse> uses, List<PartUse> usedBy, List<UseCaseRow> useCases,
            List<ApplicationCard.FileLink> files) implements View {
    }

    /**
     * A box of a drawn view.
     *
     * @param id    identifier within the drawing
     * @param ref   the element, the target of a click
     * @param title text in the box
     * @param note  smaller text, e.g. the role
     * @param group identifier of the box it lies in; {@code null} at the top
     * @param style {@code AGGREGATE}, {@code ROOT}, {@code TYPE}, {@code USE_CASE}, {@code PORT}, {@code ADAPTER},
     *              {@code NEIGHBOUR}
     * @param system      the system the box belongs to; {@code null} if none or not a box of the drawn system
     * @param systemTitle the title of that system; {@code null} without one
     * @param systemColor the color of the outline in that system, e.g. {@code #0A47B5}; {@code null} without one
     */
    record Node(String id, ElementRef ref, String title, String note, String group, String style, String system,
            String systemTitle, String systemColor) {

        /**
         * Creates a box that belongs to no system.
         *
         * @param id    identifier within the drawing
         * @param ref   the element
         * @param title text in the box
         * @param note  smaller text
         * @param group identifier of the box it lies in; {@code null} at the top
         * @param style kind of box
         */
        public Node(final String id, final ElementRef ref, final String title, final String note, final String group,
                final String style) {
            this(id, ref, title, note, group, style, null, null, null);
        }
    }

    /**
     * A system in the legend of the drawn system.
     *
     * @param name   name of the system
     * @param title  title from the catalogue, else the name
     * @param origin {@code workspace} or {@code catalog}: where the system of its boxes comes from
     * @param color  the color of the outline of its boxes, e.g. {@code #0A47B5}
     */
    record SystemLegendRow(String name, String title, String origin, String color) {
    }

    /**
     * A line of a drawn view.
     *
     * @param from   identifier of the start box
     * @param to     identifier of the end box
     * @param label  text on the line; {@code null} if none
     * @param dashed {@code true} for a weaker relation
     */
    record Edge(String from, String to, String label, boolean dashed) {
    }

    /**
     * A part used by or using another one.
     *
     * @param ref      the other part
     * @param kind     kind of relation; {@code null} if not declared
     * @param evidence number of uses in the code
     */
    record PartUse(ElementRef ref, String kind, int evidence) {
    }

    /**
     * One use case as a path through the layers.
     *
     * @param ref           the use case
     * @param part          its part; {@code null} without parts
     * @param kind          {@code READ}, {@code WRITE} or {@code UNKNOWN}
     * @param input         command or query; {@code null} if none
     * @param columns       callers, entry, application, domain, exit and targets, from left to right
     * @param openEnds      open ends with their reason
     * @param continuations use cases it starts in other applications
     * @param startedBy     use cases of other applications that start it
     * @param files         images of the use case
     * @param links         calls between the boxes of the columns, drawn as lines
     * @param calls         the calls that make the links, with calling method and line, for the code at the call
     * @param ways          the paths of handovers it is part of, up to the channel at their end
     */
    record UseCase(ElementRef ref, ElementRef part, String kind, ElementRef input, List<Column> columns,
            List<OpenEnd> openEnds, List<Continuation> continuations, List<ElementRef> startedBy,
            List<ApplicationCard.FileLink> files, List<Link> links, List<UseCaseCall> calls,
            List<HandoverWay> ways) implements View {
    }

    /**
     * A line between two boxes of a use case.
     *
     * @param from         the box it starts at
     * @param to           the box it ends at
     * @param viaInterface it reaches one of several implementations of an interface
     */
    record Link(ElementRef from, ElementRef to, boolean viaInterface) {
    }

    /**
     * A call in a use case.
     *
     * @param from   the calling type
     * @param method the calling method; empty if unknown
     * @param to     the called type
     * @param called the called method
     * @param line   the line of the call in the source of the calling type; {@code 0} if unknown
     */
    record UseCaseCall(ElementRef from, String method, ElementRef to, String called, int line) {
    }

    /**
     * A column of the path of a use case.
     *
     * @param key   {@code CALLERS}, {@code ENTRY}, {@code APPLICATION}, {@code DOMAIN}, {@code EXIT}, {@code TARGETS}
     * @param boxes the boxes, top to bottom
     */
    record Column(String key, List<Box> boxes) {
    }

    /**
     * A box in a column.
     *
     * @param ref   the element; {@code null} for a box that leads nowhere, e.g. an HTTP call from outside
     * @param label text in the box
     * @param note  smaller text, e.g. the role or the access
     * @param open       {@code true} for an open end
     * @param configured {@code true} for a table whose access is set in the configuration
     */
    record Box(ElementRef ref, String label, String note, boolean open, boolean configured) {

        /**
         * Creates a box without an access set in the configuration.
         *
         * @param ref   the element or {@code null}
         * @param label text
         * @param note  smaller text or {@code null}
         * @param open  open end
         */
        public Box(final ElementRef ref, final String label, final String note, final boolean open) {
            this(ref, label, note, open, false);
        }
    }

    /**
     * An open end.
     *
     * @param type   where the chain ends
     * @param reason why, e.g. {@code NO_ROLE}
     */
    record OpenEnd(ElementRef type, String reason) {
    }

    /**
     * Use cases started in another application.
     *
     * @param application the other application
     * @param via         client or channel
     * @param certainty   {@code CERTAIN}, {@code POSSIBLE} or {@code ASYNCHRONOUS}
     * @param useCases    the use cases started there
     */
    record Continuation(ElementRef application, String via, String certainty, List<ElementRef> useCases) {
    }

    /**
     * One type with its assignment, where it appears, its relations and findings.
     *
     * @param ref       the type
     * @param kind      {@code CLASS}, {@code INTERFACE}, {@code RECORD} …
     * @param roles     roles with their source
     * @param editable  {@code false} if a role comes from the code and the configuration cannot change it
     * @param layer     layer; {@code null} if none
     * @param module    module; {@code null} if unknown
     * @param part      part; {@code null} without one
     * @param partBasis on what the part rests, e.g. {@code PACKAGE} or {@code DERIVED}; {@code null} without part
     * @param useCases  use cases it takes part in, with its layer there
     * @param relations relations to other types
     * @param findings  findings about it
     * @param source    whether its source can be shown
     * @param files     images it appears in
     */
    record Type(ElementRef ref, String kind, List<RoleRow> roles, boolean editable, String layer, String module,
            ElementRef part, String partBasis, List<Occurrence> useCases, List<RelationOfType> relations,
            List<ApplicationCard.Finding> findings, SourceInfo source, List<ApplicationCard.FileLink> files)
            implements View {
    }

    /**
     * A role of a type with where it comes from.
     *
     * @param family     {@code DDD} or {@code HEXAGONAL}
     * @param role       the role
     * @param sourceKind {@code CODE_MARKER_DLC}, {@code JMOLECULES}, {@code YAML_CLASS}, {@code YAML_RULE},
     *                   {@code HEURISTIC}
     * @param sourceRef  the rule, single assignment, marker or annotation; {@code null} if unknown
     * @param details    details of the role, e.g. the identity field
     * @param overruled  roles of the same family that did not take effect
     */
    record RoleRow(String family, String role, String sourceKind, String sourceRef,
            Map<String, String> details, List<String> overruled) {
    }

    /**
     * A use case a type takes part in.
     *
     * @param useCase the use case
     * @param layer   layer of the type in its view
     */
    record Occurrence(ElementRef useCase, String layer) {
    }

    /**
     * A relation of a type.
     *
     * @param kind     kind, e.g. {@code CONTAINS}
     * @param label    label; {@code null} if none
     * @param other    the type at the other end
     * @param outgoing {@code true} if the type is the start
     */
    record RelationOfType(String kind, String label, ElementRef other, boolean outgoing) {
    }

    /**
     * Whether the source of a type can be shown.
     *
     * @param available {@code true} if the source file is known
     * @param path      path of the file; {@code null} if not available
     * @param reason    why not; {@code null} if available
     */
    record SourceInfo(boolean available, String path, String reason) {
    }

    /**
     * Everything that reaches a table, an external system or a channel, across all applications.
     *
     * @param ref  the target
     * @param rows use cases with their access and way
     */
    record Reach(ElementRef ref, List<ReachRow> rows) implements View {
    }

    /**
     * A use case reaching a target.
     *
     * @param application the application of the use case
     * @param useCase     the use case
     * @param access      kind of access, e.g. {@code READ}, {@code WRITE}, {@code SEND}
     * @param via         the use case of another application it goes through; {@code null} if direct
     */
    record ReachRow(ElementRef application, ElementRef useCase, String access, ElementRef via) {
    }

    /**
     * An offered or used interface with its operations and the other side.
     *
     * @param ref        the interface
     * @param offered    {@code true} if offered
     * @param operations its operations
     * @param callers    for an offered one: who calls it
     * @param target     for a used one: the application or external system called; {@code null} if unknown
     * @param files      for an offered one: the images of the diagrams of the inbound adapters implementing it
     * @param specifications the specifications whose operations it carries out or calls
     */
    record Interface(ElementRef ref, boolean offered, List<Operation> operations, List<ElementRef> callers,
            ElementRef target, List<ApplicationCard.FileLink> files, List<ElementRef> specifications)
            implements View {
    }

    /**
     * An operation of an interface.
     *
     * @param name    name of the method
     * @param method  HTTP method; {@code null} if unknown
     * @param path    HTTP path; {@code null} if unknown
     * @param useCase the use case it starts; {@code null} if unknown
     */
    record Operation(String name, String method, String path, ElementRef useCase) {
    }

    /**
     * Hits of a search across all applications.
     *
     * @param query  the query
     * @param groups the hits by kind, in a fixed order of kinds; kinds without hits are left out
     */
    record Search(String query, List<SearchGroup> groups) implements View {
    }

    /**
     * The hits of one kind.
     *
     * @param kind   the kind of the elements
     * @param hits   the best hits, best first
     * @param more   number of further hits not listed
     * @param moreIn the further hits by application, for kinds that an application lists; empty otherwise
     */
    record SearchGroup(ElementRef.Kind kind, List<SearchHit> hits, int more, List<SearchCount> moreIn) {
    }

    /**
     * One hit of a search.
     *
     * @param ref      the element
     * @param role     role of a type, of the entry of a use case or of the adapter or client of an interface, or the
     *                 classification of a part; {@code null} for other kinds and without one
     * @param useCases number of the use cases of an application, or of those reaching a table, channel or external
     *                 system; {@code null} for other kinds
     */
    record SearchHit(ElementRef ref, String role, Integer useCases) {

        /**
         * Creates a hit without a number of use cases.
         *
         * @param ref  the element
         * @param role the role or {@code null}
         */
        public SearchHit(final ElementRef ref, final String role) {
            this(ref, role, null);
        }
    }

    /**
     * Number of further hits in one application.
     *
     * @param application the application
     * @param count       number of hits
     */
    record SearchCount(String application, int count) {
    }

    /**
     * What the user may do to correct the assignment of a type, with the values that are valid.
     *
     * @param ref         the type
     * @param roles       its roles now, with their source
     * @param choices     roles that may be assigned: none of a family whose role comes from the code
     * @param codeRoles   roles from the code, which cannot be changed
     * @param fields      fields of the type, candidates for an identity
     * @param aggregates  aggregate roots of the application, candidates for a repository
     * @param parts       parts of the application
     * @param entry       {@code true} if the configuration has a single assignment of the type
     * @param proposal    what the last analysis of this session proposes for it; {@code null} if none
     * @param file        path of the configuration file
     * @param fingerprint fingerprint of the configuration file as read
     */
    record FixOptions(ElementRef ref, List<RoleRow> roles, List<String> choices, List<RoleRow> codeRoles,
            List<FieldRow> fields, List<ElementRef> aggregates, List<String> parts, boolean entry, Proposal proposal,
            String file, String fingerprint) implements View {
    }

    /**
     * The port methods through which a use case reaches a table, with the access each has to it, for setting the
     * access in the configuration.
     *
     * @param useCase     the use case
     * @param table       name of the table
     * @param methods     the port methods, sorted by name
     * @param file        path of the configuration file
     * @param fingerprint fingerprint of the configuration file as read
     */
    record AccessOptions(ElementRef useCase, String table, List<AccessMethod> methods, String file,
            String fingerprint) implements View {
    }

    /**
     * A port method reaching a table, with its access to it.
     *
     * @param method     {@code Type.method} with the qualified name of the port, as it is written into the
     *                   configuration if it has no setting yet
     * @param port       the port
     * @param name       name of the method
     * @param adapters   the adapters doing the work for it
     * @param derived    access derived from the names: {@code READ} or {@code WRITE}
     * @param configured access set in the configuration: {@code read}, {@code write} or {@code none}; {@code null}
     *                   if none
     * @param scope      where the setting is: {@code METHOD} for all tables of the method, {@code TABLE} for an
     *                   exception for this table; {@code null} if none
     * @param target     where setting an access writes it: {@code METHOD} or {@code TABLE}
     * @param tables     all tables the method reaches, sorted
     */
    record AccessMethod(String method, ElementRef port, String name, List<ElementRef> adapters, String derived,
            String configured, String scope, String target, List<String> tables) {
    }

    /**
     * A field of a type.
     *
     * @param name name
     * @param type qualified name of its type
     */
    record FieldRow(String name, String type) {
    }

    /**
     * What the analysis proposes for a type.
     *
     * @param roles      proposed roles
     * @param details    proposed details, e.g. the identity field
     * @param confidence {@code HIGH}, {@code MEDIUM} or {@code LOW}
     * @param evidence   the signs it rests on
     * @param rule       the proposed rule that gives the roles; {@code null} for a single assignment
     */
    record Proposal(List<String> roles, Map<String, String> details, String confidence,
            List<String> evidence, String rule) {
    }

    /**
     * Result of the last analysis of an application in this session.
     *
     * @param application the application
     * @param run         {@code false} if the analysis has not run yet
     * @param profile     selected profile; {@code null} before a run
     * @param status      {@code COMPLETE} or {@code PARTIAL}; {@code null} before a run
     * @param agreement   share of types whose roles agree with the configuration; {@code null} before a run
     * @param deviations  types where the analysis says something else than the configuration
     * @param rules       proposed rules
     * @param finished    when the analysis ended; {@code null} before a run
     */
    record Analysis(ElementRef application, boolean run, String profile, String status, Double agreement,
            List<Deviation> deviations, List<ProposedRule> rules, Instant finished) implements View {
    }

    /**
     * A type where the analysis says something else than the configuration.
     *
     * @param type       the type
     * @param existing   roles now
     * @param source     where the roles now come from; {@code null} without roles
     * @param proposal   what the analysis proposes
     * @param entry      {@code true} if a single assignment exists, which keeps precedence over a rule
     */
    record Deviation(ElementRef type, List<String> existing, String source, Proposal proposal, boolean entry) {
    }

    /**
     * A rule the analysis proposes.
     *
     * @param id         identifier
     * @param pattern    package pattern
     * @param roles      roles
     * @param matches    number of types it matches
     * @param confidence {@code HIGH}, {@code MEDIUM} or {@code LOW}
     * @param kind       kind of type, e.g. {@code record}; {@code null} for every kind
     * @param nameSuffix suffix of the name; {@code null} for every name
     * @param supertype  supertype; {@code null} for none
     * @param priority   priority
     * @param query      {@code true} for queries
     */
    record ProposedRule(String id, String pattern, List<String> roles, int matches, String confidence, String kind,
            String nameSuffix, String supertype, int priority, boolean query) {
    }

    /**
     * Rules, single assignments and parts of an application, with how many types each takes.
     *
     * @param application     the application
     * @param file            path of the configuration file
     * @param fingerprint     fingerprint of the configuration file as read
     * @param partitionKind   what the parts are, e.g. {@code bounded-context}; {@code null} without parts
     * @param rules           the rules in the order of the file
     * @param entries         the single assignments
     * @param parts           the parts
     * @param moduleProposals the parts the Maven modules propose when they are cut by subject, without those
     *                        declared already
     */
    record Configuration(ElementRef application, String file, String fingerprint, String partitionKind,
            List<RuleRow> rules, List<EntryRow> entries, List<PartConfig> parts,
            List<ModuleProposal> moduleProposals) implements View {
    }

    /**
     * A part the Maven modules propose.
     *
     * @param name    proposed name
     * @param modules its modules
     * @param common  {@code true} for a common part (shared kernel)
     * @param types   number of its types that need a part
     * @param reason  why it is proposed, in English
     */
    record ModuleProposal(String name, List<String> modules, boolean common, int types, String reason) {
    }

    /**
     * What holds in a run of an application besides its file: the conventions with switch and effect, the entries
     * they add and the entries of the file they cover.
     *
     * @param application  the application
     * @param file         path of the configuration file
     * @param fingerprint  fingerprint of the configuration file as read, for removing an entry
     * @param profile      the architecture profile whose rules hold; {@code null} for none
     * @param profileNamed {@code true} if the file names the profile, {@code false} if it was recognised
     * @param profileRoles number of types that got their role from the rules of the profile
     * @param conventions  every convention in a fixed order
     * @param added        entries the conventions add to the configuration of the run
     * @param redundant    entries of the file a convention covers, which can be left out
     */
    record EffectiveConfiguration(ElementRef application, String file, String fingerprint, String profile,
            boolean profileNamed, int profileRoles, List<ConventionRow> conventions, List<AddedEntry> added,
            List<RedundantRow> redundant) implements View {
    }

    /**
     * A convention of the run.
     *
     * @param id       identifier as in the section {@code conventions} of the file
     * @param holds    {@code false} if the file switches it off
     * @param decided  number of types or entries it decided
     * @param examples some of them
     */
    record ConventionRow(String id, boolean holds, int decided, List<String> examples) {
    }

    /**
     * An entry a convention adds to the configuration of the run.
     *
     * @param convention identifier of the convention
     * @param section    section of the configuration, e.g. {@code scope.ignorePackages}
     * @param entry      the entry
     */
    record AddedEntry(String convention, String section, String entry) {
    }

    /**
     * An entry of the file a convention covers.
     *
     * @param section   section of the file, e.g. {@code rules}
     * @param entry     the entry: identifier of a rule, class of a single assignment or a pattern
     * @param coveredBy what covers it, e.g. {@code profileRules:hexagonal}
     * @param type      the qualified name of the type of a single assignment, to remove it; {@code null} otherwise
     */
    record RedundantRow(String section, String entry, String coveredBy, String type) {
    }

    /**
     * A rule with how it takes effect.
     *
     * @param index      position in the file, from 0
     * @param id         identifier; {@code null} if the rule has none
     * @param pattern    package pattern
     * @param kind       kind of type; {@code null} for every kind
     * @param nameSuffix suffix of the name; {@code null} for every name
     * @param supertype  supertype; {@code null} for none
     * @param roles      roles it gives
     * @param priority   priority
     * @param query      {@code true} for queries
     * @param ignore     {@code true} if it excludes the matched types
     * @param hits       types it matches
     * @param effective  types that get their role from it
     * @param marks      {@code NO_HITS}, {@code SHADOWED}
     */
    record RuleRow(int index, String id, String pattern, String kind, String nameSuffix, String supertype,
            List<String> roles, int priority, boolean query, boolean ignore, int hits, int effective,
            List<String> marks) {
    }

    /**
     * A single assignment.
     *
     * @param type   the type
     * @param roles  its roles
     * @param ignore {@code true} if it excludes the type
     */
    record EntryRow(ElementRef type, List<String> roles, boolean ignore) {
    }

    /**
     * A part as configured.
     *
     * @param name        name
     * @param description description; {@code null} for none
     * @param packages    package patterns
     * @param aggregates  aggregates named for it
     * @param classes     classes named for it
     * @param modules     Maven modules named for it
     * @param types       number of types in it
     * @param related     {@code true} if a relation between parts names it
     */
    record PartConfig(String name, String description, List<String> packages, List<String> aggregates,
            List<String> classes, List<String> modules, int types, boolean related) {
    }

    /**
     * Settings of the web UI kept in the workspace file, with the repository they apply to.
     *
     * @param recording     {@code true} if full runs are recorded as a commit
     * @param quickRun      {@code true} if a correction is followed by a quick run
     * @param commitMessage template of the commit message; {@code null} for the default
     * @param repository    root of the repository of the workspace; {@code null} if there is none
     * @param branch        current branch; {@code null} if detached or without repository
     * @param blocked       why a commit is not possible now, e.g. {@code NO_IDENTITY}; {@code null} if it is
     * @param file          path of the workspace file
     * @param fingerprint   fingerprint of the workspace file as read
     * @param checkouts     absolute folder for copies of states and fetched repositories
     * @param checkoutsSet  {@code true} if the workspace file names the folder, {@code false} for the default
     * @param graphvizDot   path of the Graphviz program set for this computer; {@code null} if none is set
     * @param graphvizUsed  the Graphviz program large diagrams are laid out with now; {@code null} if there is none
     * @param machineFile   the file with the settings for this computer, for all workspaces
     * @param intellij      path of the program of IntelliJ IDEA set for this computer; {@code null} if none is set
     * @param intellijUsed  the program that opens files in IntelliJ IDEA now; {@code null} if there is none
     * @param vscode        path of the program of VS Code set for this computer; {@code null} if none is set
     * @param vscodeUsed    the program that opens files in VS Code now; {@code null} if there is none
     * @param buildDependencies whether runs fetch missing dependencies of charts; {@code null} if the workspace
     *                      names no deliveries
     */
    record Settings(boolean recording, boolean quickRun, String commitMessage, String repository, String branch,
            String blocked, String file, String fingerprint, String checkouts, boolean checkoutsSet,
            String graphvizDot, String graphvizUsed, String machineFile, String intellij, String intellijUsed,
            String vscode, String vscodeUsed, Boolean buildDependencies) implements View {
    }

    /**
     * Changes of the configuration of an application that are not committed yet, against the last commit of its
     * repository.
     *
     * @param application the application
     * @param file        path of the configuration file
     * @param repository  root of the repository of the file; {@code null} if it lies in none
     * @param changed     {@code true} if the file differs from the last commit
     * @param excerpt     the differences with lines around them
     * @param fingerprint fingerprint of the file as read
     */
    record PendingChanges(ElementRef application, String file, String repository, boolean changed,
            List<CorrectionResult.ExcerptLine> excerpt, String fingerprint) implements View {
    }

    /**
     * The recorded states of an application or of the whole workspace: every commit that changed a model export,
     * newest first, with the working state on top if it is not committed.
     *
     * @param subject    the application, or the system for the whole workspace
     * @param repository root of the repository of the workspace; {@code null} if there is none
     * @param reason     why there is no history: {@code NO_REPOSITORY}, {@code IGNORED} if Git ignores the outputs,
     *                   {@code EMPTY} without any commit; {@code null} if there are states
     * @param entries    the states of this page
     * @param more       {@code true} if older states follow
     */
    record History(ElementRef subject, String repository, String reason, List<HistoryEntry> entries, boolean more)
            implements View {
    }

    /**
     * A state in the history.
     *
     * @param id      commit id, or {@code WORKING} for the state that is not committed
     * @param time    when it was committed; {@code null} for the working state
     * @param author  author; {@code null} for the working state
     * @param subject first line of the message; {@code null} for the working state
     * @param project state of the documented project: its commit, or its version; {@code null} if unknown
     * @param figures key figures; {@code null} if the model export cannot be read
     * @param problem why the model export cannot be read, e.g. an older format; {@code null} if it can
     */
    record HistoryEntry(String id, Instant time, String author, String subject, String project, Figures figures,
            String problem) {
    }

    /**
     * Key figures of a state; for the whole workspace the sums over its applications.
     *
     * @param applications     applications with a model export
     * @param types            types in scope
     * @param withoutRole      types without any role
     * @param findings         findings by severity
     * @param aggregates       aggregate roots
     * @param largestAggregate types of the largest aggregate
     * @param aggregateTypes   types in all aggregates
     * @param ports            primary and secondary ports
     * @param adapters         primary and secondary adapters
     * @param useCases         use cases
     * @param interfaces       offered and used interfaces
     */
    record Figures(int applications, int types, int withoutRole, SortedMap<String, Integer> findings, int aggregates,
            int largestAggregate, int aggregateTypes, int ports, int adapters, int useCases, int interfaces) {
    }

    /**
     * The differences between two states of the workspace, with the same logic as the architecture diff.
     *
     * @param from        the older state, a commit id or {@code WORKING}
     * @param to          the newer state
     * @param differences elements that are new, removed or changed
     */
    record Comparison(String from, String to, List<Difference> differences) implements View {
    }

    /**
     * An element that differs between two states.
     *
     * @param ref     the element; for a removed element as it was in the older state
     * @param change  {@code ADDED}, {@code REMOVED} or {@code CHANGED}
     * @param kinds   what changed, e.g. {@code ROLE_CHANGED}, {@code PART_CHANGED}, {@code RELATION_CHANGED}
     * @param added   elements it gained, e.g. a table a use case reaches now
     * @param removed elements it lost
     * @param details further changes as text, e.g. operations of an interface or relations of a type
     */
    record Difference(ElementRef ref, String change, List<String> kinds, List<ElementRef> added,
            List<ElementRef> removed, List<String> details) {
    }

    /**
     * The changes of the code of the documented projects between two states of the workspace, one entry per
     * application: the commits in between and the files changed in total.
     *
     * @param from     the older state, a commit id of the workspace
     * @param to       the newer state, a commit id or {@code WORKING}
     * @param projects the changes per application
     */
    record CodeChanges(String from, String to, List<ProjectChanges> projects) implements View {
    }

    /**
     * The changes of the code of one project between two states.
     *
     * @param ref        the application
     * @param repository root of the repository of the project; {@code null} if unknown
     * @param fromCommit commit of the project in the older state; {@code null} if unknown
     * @param toCommit   commit of the project in the newer state; {@code null} if unknown
     * @param reason     why there are no changes to show: {@code NO_REVISION} if a state does not name the commit of
     *                   the project, {@code NO_REPOSITORY}, {@code UNKNOWN_COMMIT} if a commit is not in the
     *                   repository (not fetched); {@code null} otherwise
     * @param commits    the commits in between, newest first
     * @param more       {@code true} if further commits were left out
     * @param files      the files changed in total
     */
    record ProjectChanges(ElementRef ref, String repository, String fromCommit, String toCommit, String reason,
            List<CodeCommit> commits, boolean more, List<CodeFile> files) {
    }

    /**
     * A commit of a project.
     *
     * @param id      full id
     * @param time    when it was committed
     * @param author  name of the author
     * @param subject first line of the message
     */
    record CodeCommit(String id, Instant time, String author, String subject) {
    }

    /**
     * A file changed between two states of a project.
     *
     * @param path    path relative to the root of the repository, with {@code /}
     * @param added   lines added; {@code null} for a binary file
     * @param removed lines removed; {@code null} for a binary file
     */
    record CodeFile(String path, Integer added, Integer removed) {
    }

    /**
     * The difference of one file of a project between two states.
     *
     * @param ref     the application
     * @param path    path relative to the root of the repository, with {@code /}
     * @param excerpt the lines, marked as unchanged, removed or added
     */
    record CodeDiff(ElementRef ref, String path, List<CorrectionResult.ExcerptLine> excerpt) implements View {
    }

    /**
     * A frontend: its routes as a tree, the descriptions of the interfaces it calls, the operations it uses and the
     * findings of the match.
     *
     * @param ref             the frontend
     * @param framework       the technology that read it, e.g. Angular
     * @param routes          the routes, children after their parents
     * @param specifications  the descriptions of interfaces; the application of each is the one that serves it, empty
     *                        if none fits
     * @param operations      the operations it uses or leaves unused, with their endpoints
     * @param findings        the findings of the match
     * @param missingPackages packages it uses whose code is missing
     * @param problems        what could not be read
     * @param files           diagrams and pages of the frontend
     * @param prefixes        which application serves which prefix, as the workspace file names it
     * @param applications    the applications of the workspace, to choose for a prefix
     * @param nodes           boxes of the drawn frontend: its routes and services in one group, the backends
     * @param edges           lines from the routes to the services they reach and from the services to the backends
     * @param system          the system the frontend belongs to, with title and color; {@code null} if none
     */
    record Frontend(ElementRef ref, String framework, List<RouteRow> routes, List<ElementRef> specifications,
            List<OperationRow> operations, List<FrontendFinding> findings, List<String> missingPackages,
            List<String> problems, List<ApplicationCard.FileLink> files, List<PrefixMapping> prefixes,
            List<String> applications, List<Node> nodes, List<Edge> edges, SystemLegendRow system) implements View {
    }

    /**
     * A route in the tree of a frontend.
     *
     * @param ref       the route
     * @param depth     how deep it lies below the top routes
     * @param component the component it shows; {@code null} for a redirect or a group
     * @param redirect  where it redirects to; {@code null} otherwise
     * @param lazy      whether it is loaded on demand
     * @param calls     the number of calls of interfaces it reaches
     * @param findings  the number of findings at these calls
     */
    record RouteRow(ElementRef ref, int depth, String component, String redirect, boolean lazy, int calls,
            int findings) {
    }

    /**
     * An operation of a description of interfaces as a frontend uses it.
     *
     * @param ref         the operation
     * @param application the application that serves it
     * @param method      the HTTP method
     * @param path        the path template
     * @param endpoint    the endpoint: the offered interface of the application; {@code null} if none fits
     * @param handler     the method of the adapter that handles it; {@code null} without endpoint or if the adapter
     *                    registers its routes in the constructor
     * @param useCase     the use case it starts; {@code null} if unknown
     * @param callers     the number of calls of the frontend
     */
    record OperationRow(ElementRef ref, ElementRef application, String method, String path, ElementRef endpoint,
            String handler, ElementRef useCase, int callers) {
    }

    /**
     * A finding of the match of a frontend.
     *
     * @param kind    e.g. {@code unused-operation}
     * @param element the call or operation
     * @param reason  why
     */
    record FrontendFinding(String kind, String element, String reason) {
    }

    /**
     * A call of an interface in the code of a frontend.
     *
     * @param owner      the class or store that makes it
     * @param member     its member
     * @param method     the HTTP method
     * @param path       the address; {@code null} if not known
     * @param location   file and line
     * @param operation  the operation it reaches; {@code null} if none
     */
    record CallRow(String owner, String member, String method, String path, String location, ElementRef operation) {
    }

    /**
     * A route: its components, the services and store elements, the operations of its calls with endpoint and use
     * case, and the findings at them.
     *
     * @param ref        the route
     * @param frontend   its frontend
     * @param component  the component it shows
     * @param components the components it shows, the external ones marked
     * @param services   the services and stores whose calls it reaches
     * @param calls      the calls it reaches
     * @param operations the operations of these calls
     * @param findings   the findings at these calls
     * @param files      its diagram
     * @param nodes      boxes of the drawn route: the route, its own components and services in one group, the
     *                   backends
     * @param edges      lines from the route to its component, from components to the components they contain and
     *                   the services they use, from the services to the backends
     */
    record Route(ElementRef ref, ElementRef frontend, String component, List<String> components,
            List<String> services, List<CallRow> calls, List<OperationRow> operations,
            List<FrontendFinding> findings, List<ApplicationCard.FileLink> files, List<Node> nodes,
            List<Edge> edges) implements View {
    }

    /**
     * A component or service of a frontend: where it is declared, where it appears and what it uses and calls.
     *
     * @param ref        the component or service
     * @param frontend   its frontend
     * @param kind       {@code COMPONENT} or {@code SERVICE}
     * @param selector   the element name of a component in templates; {@code null} for a service or without one
     * @param location   file and line of its declaration, relative to the folder of the frontend
     * @param routes     the routes that show the component or reach the service
     * @param uses       the components and services it uses: child components and injected services
     * @param usedBy     the components and services that use it
     * @param calls      the calls of interfaces it makes
     * @param operations the operations of these calls
     * @param nodes      boxes of the drawing: it, what uses it, what it uses, the backends of its calls
     * @param edges      lines between them
     */
    record FrontendElement(ElementRef ref, ElementRef frontend, String kind, String selector, String location,
            List<ElementRef> routes, List<ElementRef> uses, List<ElementRef> usedBy, List<CallRow> calls,
            List<OperationRow> operations, List<Node> nodes, List<Edge> edges) implements View {
    }

    /**
     * An operation with the calls of the frontends that use it and the routes that reach them.
     *
     * @param ref           the operation
     * @param row           what is known of it
     * @param specification the description it belongs to
     * @param calls         the calls that use it
     * @param routes        the routes that reach these calls
     * @param frontend      the frontend that makes these calls
     */
    record OperationDetail(ElementRef ref, OperationRow row, String specification, List<CallRow> calls,
            List<ElementRef> routes, ElementRef frontend) implements View {
    }

    /**
     * A description of interfaces: where it comes from, the backend it belongs to, its operations with endpoint and
     * use case, the frontends and routes that use it and what does not fit.
     *
     * @param ref        the description
     * @param source     where it was read from: a file, an artifact or an address
     * @param file       the file in the folder of the workspace, to open in the view of the files; {@code null} if it
     *                   is no file there
     * @param provider   the backend it belongs to; {@code null} if none fits
     * @param operations its operations
     * @param consumers  the frontends that use it
     * @param routes     the routes whose calls reach its operations
     * @param unmatched  calls of the frontends to the backend that no operation fits
     * @param findings   unused operations and operations without endpoint
     * @param providers  the applications that provide it as contract of the system
     * @param users      the participants that use it, those the workspace names marked
     * @param deviations where the code deviates from it
     */
    record Specification(ElementRef ref, String source, String file, ElementRef provider,
            List<OperationRow> operations, List<ElementRef> consumers, List<ElementRef> routes,
            List<CallRow> unmatched, List<FrontendFinding> findings, List<ContractProviderRow> providers,
            List<ContractUserRow> users, List<ContractDeviationRow> deviations) implements View {
    }

    /**
     * An application that provides a specification.
     *
     * @param application the application
     * @param declared    whether the workspace or the catalogue names it as provider
     * @param covered     the number of operations its code carries out
     * @param operations  the number of operations of the specification
     * @param stages      the stages in which its endpoints were found, each once in the order of the stages, e.g.
     *                    {@code withoutServerBase}
     */
    record ContractProviderRow(ElementRef application, boolean declared, int covered, int operations,
            List<String> stages) {

        /**
         * Copies the stages.
         *
         * @param application the application
         * @param declared    whether it is named as provider
         * @param covered     operations carried out
         * @param operations  operations of the specification
         * @param stages      {@code null} becomes empty
         */
        public ContractProviderRow {
            stages = stages == null ? List.of() : List.copyOf(stages);
        }
    }

    /**
     * A participant that uses a specification.
     *
     * @param participant the application or frontend
     * @param via         how: {@code client}, {@code processStep}, {@code frontend} or {@code declaration}
     * @param through     the client or the step of the process; empty otherwise
     * @param declared    whether the workspace names it as user
     * @param operations  the operations it uses, by their identifier
     */
    record ContractUserRow(ElementRef participant, String via, String through, boolean declared,
            List<String> operations) {
    }

    /**
     * A deviation of the code from a specification.
     *
     * @param kind        e.g. {@code operationWithoutEndpoint}
     * @param application the application; {@code null} for the specification as a whole
     * @param subject     the operation or the endpoint; empty for the specification as a whole
     */
    record ContractDeviationRow(String kind, ElementRef application, String subject) {
    }

    /**
     * A description of interfaces in a list.
     *
     * @param ref        the description
     * @param provider   the backend it belongs to; {@code null} if none fits
     * @param operations the number of its operations
     * @param consumers  the frontends that use it
     */
    record SpecificationRow(ElementRef ref, ElementRef provider, int operations, List<ElementRef> consumers) {
    }

    /**
     * The message channels of an application: name or key with its values per profile, technology, direction, types
     * and the contract channel with what the assignment rests on, or the contract channels to choose from.
     *
     * @param application      the application
     * @param channels         its named channels
     * @param contractChannels all contract channels of the workspace, as {@code specification#channel}, to choose from
     */
    record Channels(ElementRef application, List<ChannelRow> channels, List<String> contractChannels)
            implements View {
    }

    /**
     * A message channel of an application.
     *
     * @param name            name or configuration key
     * @param technology      technology
     * @param direction       {@code in} or {@code out}
     * @param adapter         the sending or receiving class; {@code null} if not in the model
     * @param configKey       configuration key; {@code null} if the name stands in the code
     * @param values          values of the key per profile, e.g. {@code prod: orders}
     * @param messageTypes    the types sent or received
     * @param contractChannel the assigned contract channel as {@code specification#channel}; {@code null} if none
     * @param basis           what the assignment rests on; {@code null} if none
     * @param candidates      the contract channels to choose from; empty with assignment
     * @param contractTitle   the title of the assigned contract channel, else its name; {@code null} if none
     */
    record ChannelRow(String name, String technology, String direction, ElementRef adapter, String configKey,
            List<String> values, List<ElementRef> messageTypes, String contractChannel, String basis,
            List<String> candidates, String contractTitle) {
    }

    /**
     * The BPMN processes of an application.
     *
     * @param application the application
     * @param processes   one row per process
     */
    record Processes(ElementRef application, List<ProcessRow> processes) implements View {
    }

    /**
     * A process in the list of an application.
     *
     * @param ref        the process
     * @param versions   number of versions
     * @param deployed   {@code true} if a version is deployed
     * @param steps      number of steps that hand work to code
     * @param bound      number of those with a performer
     * @param deployedBy the applications deploying it
     */
    record ProcessRow(ElementRef ref, int versions, boolean deployed, int steps, int bound, List<String> deployedBy) {
    }

    /**
     * One process: its versions, the elements of the shown version with work type and performers, the
     * participants and message flows, and its findings.
     *
     * @param ref          the process
     * @param application  the application
     * @param version      number of the shown version, from 1 for the leading one
     * @param versions     all versions
     * @param elements     the elements of the shown version in the order of the file
     * @param participants participants of the collaboration
     * @param messageFlows message flows of the collaboration
     * @param deployedBy   the applications deploying it
     * @param differences  elements only some versions have
     * @param findings     findings about the process, as text
     * @param messages     messages of the leading version with senders and channel
     * @param errors       errors of the leading version with throwers
     * @param variables    variables of the leading version with readers and writers
     * @param deliveries   the environments and deliveries the application of a deployed process is delivered with
     */
    record ProcessDetail(ElementRef ref, ElementRef application, int version, List<ProcessVersionRow> versions,
            List<ProcessElementRow> elements, List<ProcessParticipantRow> participants,
            List<ProcessFlowRow> messageFlows, List<String> deployedBy, List<String> differences,
            List<String> findings, List<ProcessMessageRow> messages, List<ProcessErrorRow> errors,
            List<ProcessVariableRow> variables, List<ProcessDeliveryRow> deliveries) implements View {
    }

    /**
     * A delivery of the application of a process into an environment.
     *
     * @param environment the environment
     * @param definition  name of the definition of the delivery
     * @param chart       the chart in the environment, leading to the tree of resources of the application there
     * @param release     name the resources are rendered with
     * @param namespace   target namespace
     */
    record ProcessDeliveryRow(ElementRef environment, String definition, ElementRef chart, String release,
            String namespace) {
    }

    /**
     * A message of a process.
     *
     * @param name     its name
     * @param elements the elements naming it
     * @param waits    {@code true} if an element waits for it
     * @param external {@code true} if it comes from outside the model
     * @param senders  the classes sending or correlating it
     * @param channel  the channel or contract channel it goes through; {@code null} if unknown
     * @param basis    how the channel is known: {@code name} or {@code configuration}; {@code null} without channel
     */
    record ProcessMessageRow(String name, List<ElementRef> elements, boolean waits, boolean external,
            List<ElementRef> senders, ElementRef channel, String basis) {
    }

    /**
     * An error of a process.
     *
     * @param code     its code
     * @param elements the elements naming it
     * @param throwers the classes throwing it
     */
    record ProcessErrorRow(String code, List<ElementRef> elements, List<ElementRef> throwers) {
    }

    /**
     * A variable of a process.
     *
     * @param name    its name
     * @param readers the elements reading it
     * @param writers the elements and classes writing it
     */
    record ProcessVariableRow(String name, List<ElementRef> readers, List<ElementRef> writers) {
    }

    /**
     * A version of a process.
     *
     * @param number   number, from 1 for the leading one
     * @param label    the file, with its source if it comes from a further one
     * @param leading  {@code true} for the leading version
     * @param deployed {@code true} if deployed
     * @param layout   {@code true} if the file carries a drawing
     */
    record ProcessVersionRow(int number, String label, boolean leading, boolean deployed, boolean layout) {
    }

    /**
     * An element of a process.
     *
     * @param ref        the element, {@code PROCESS_STEP} with {@code key#element}
     * @param kind       kind, e.g. {@code service-task}
     * @param event      event definition of an event, e.g. {@code message}; {@code null} otherwise
     * @param workType   work type handed to code; {@code null} without
     * @param companions further work types, e.g. of listeners, with their event
     * @param performers the code performing it
     * @param line       line of the element in the file; 0 if unknown
     * @param details    called process, decision, message, error, timer, attached element
     * @param needsCode  {@code true} if the element hands work to code
     * @param code       the classes sending, receiving or throwing the message or error the element names
     * @param called     the process a call activity starts, in this or another application; {@code null} if
     *                   unknown or not a call activity
     * @param calls      the other systems of the workspace the code performing the step calls, known after the
     *                   system overview
     */
    record ProcessElementRow(ElementRef ref, String kind, String event, String workType, List<String> companions,
            List<ProcessPerformerRow> performers, int line, List<String> details, boolean needsCode,
            List<ElementRef> code, ElementRef called, List<ProcessCallRow> calls) {
    }

    /**
     * Another system a step calls: the code performing it reaches a client of an outbound adapter or a channel the
     * system receives from.
     *
     * @param participant the application or external system called
     * @param target      the offered interface of an application or the channel; {@code null} if not known
     * @param client      the client the code calls it with; {@code null} for a channel
     * @param label       the system with interface or channel for people, e.g. {@code inventory (StockApi)}
     */
    record ProcessCallRow(ElementRef participant, ElementRef target, ElementRef client, String label) {
    }

    /**
     * The code performing a step.
     *
     * @param type        the class
     * @param method      the method; empty if the class as a whole performs it
     * @param application the application it belongs to
     * @param basis       how its work type is named, e.g. {@code constant}
     * @param line        first line of the method in the source file; 0 if unknown
     * @param constant    the class declaring the constant that names the work type; {@code null} if none
     */
    record ProcessPerformerRow(ElementRef type, String method, String application, String basis, int line,
            ElementRef constant) {
    }

    /**
     * A participant of the collaboration of a process.
     *
     * @param id       identifier
     * @param name     name; {@code null} without
     * @param process  the process it runs; {@code null} for a participant outside
     * @param external {@code true} for a participant without process in the file
     */
    record ProcessParticipantRow(String id, String name, String process, boolean external) {
    }

    /**
     * A message flow between participants or elements.
     *
     * @param name name; {@code null} without
     * @param from the sending participant or element, by its name
     * @param to   the receiving participant or element, by its name
     */
    record ProcessFlowRow(String name, String from, String to) {
    }

    /**
     * The text of a version of a process model, for drawing it in the browser.
     *
     * @param ref     the process
     * @param version number of the version
     * @param text    the BPMN text
     */
    record ProcessModelText(ElementRef ref, int version, String text) implements View {
    }

    /**
     * One step of a process with what its performers lead to.
     *
     * @param ref     the step, {@code PROCESS_STEP} with {@code key#element}
     * @param process the process
     * @param element the element with its work type and performers
     * @param chains  per performer of the own application the chain into the use cases
     */
    record ProcessStep(ElementRef ref, ElementRef process, ProcessElementRow element, List<StepChain> chains)
            implements View {
    }

    /**
     * What a performer of a step leads to: use cases, outbound ports, outbound adapters and their endpoints.
     *
     * @param performer the performing class
     * @param method    the performing method; empty if the class as a whole performs it
     * @param line      first line of the method in the source file; 0 if unknown
     * @param useCases  the use cases it is or starts
     * @param ports     the outbound ports they reach
     * @param adapters  the outbound adapters behind them, e.g. clients
     * @param endpoints tables, external systems and channels at the end
     */
    record StepChain(ElementRef performer, String method, int line, List<ElementRef> useCases, List<ElementRef> ports,
            List<ElementRef> adapters, List<ElementRef> endpoints) {
    }

    /**
     * The process map of the system: the processes of the applications in a column per application, with the
     * applications performing their steps, the applications those call, the processes they start and the processes
     * their messages reach.
     *
     * @param processes the processes, by application and key
     * @param nodes     the drawing: a frame per application with its processes and the applications taking part
     * @param edges     the lines of the drawing
     */
    record ProcessMap(List<ProcessMapRow> processes, List<Node> nodes, List<Edge> edges) implements View {
    }

    /**
     * A process on the process map.
     *
     * @param process    the process
     * @param deployed   whether its application deploys it
     * @param performers the applications performing its steps
     * @param reached    the applications or systems the performers call
     * @param starts     the processes its call activities start
     * @param missing    the processes it starts that no application of the workspace holds
     * @param messages   the messages it or its performers send, as {@code message → process}
     * @param deliveries the charts it is delivered with, one per environment, each leading to the tree of resources
     */
    record ProcessMapRow(ElementRef process, boolean deployed, List<ElementRef> performers, List<ElementRef> reached,
            List<ElementRef> starts, List<String> missing, List<ProcessMapMessage> messages,
            List<ElementRef> deliveries) {
    }

    /**
     * A message from one process to another.
     *
     * @param message the name of the message
     * @param target  the waiting process
     * @param basis   {@code model} if the model throws it, {@code code} if code of a performer publishes it
     */
    record ProcessMapMessage(String message, ElementRef target, String basis) {
    }

    /**
     * The performers of an application and those whose work type is known only at run time.
     *
     * @param application the application
     * @param performers  the bound performers
     * @param open        the open performers
     * @param proposal    lines of a proposal for {@code processes.workers}; empty without open performers
     */
    record Performers(ElementRef application, List<PerformerRow> performers, List<OpenPerformerRow> open,
            List<String> proposal) implements View {
    }

    /**
     * A performer with the steps it performs.
     *
     * @param type     the class
     * @param method   the method; empty if the class as a whole performs it
     * @param line     first line of the method; 0 if unknown
     * @param workType the work type or element it names
     * @param basis    how the work type is named, e.g. {@code constant}
     * @param steps    the steps it performs
     * @param useCases the use cases it is or starts
     */
    record PerformerRow(ElementRef type, String method, int line, String workType, String basis,
            List<ElementRef> steps, List<ElementRef> useCases) {
    }

    /**
     * A performer whose work type is known only at run time.
     *
     * @param type   the class
     * @param method the registering method
     * @param file   the source file, relative to the source root
     * @param line   the line of the registration; 0 if unknown
     * @param reason why the work type stays open
     */
    record OpenPerformerRow(ElementRef type, String method, String file, int line, String reason) {
    }
}
