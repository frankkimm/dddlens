package de.kimmlingen.dddlens.application.model.view;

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
        View.Configuration, View.Settings, View.PendingChanges,
        View.History, View.Comparison, View.CodeChanges, View.CodeDiff {

    /**
     * Whether a workspace is open and how its applications stand; the start page uses it.
     *
     * @param open         {@code true} if a workspace is open
     * @param name         name of the workspace; {@code null} if none is open
     * @param file         path of the workspace file; {@code null} if none is open
     * @param applications the applications
     * @param outputs      the absolute folders a run writes to and whose files the web UI may show, the folder of the
     *                     workspace file first; empty if none is open
     */
    record Status(boolean open, String name, String file, List<ApplicationCard> applications, List<String> outputs)
            implements View {

        /**
         * Copies the folders.
         *
         * @param open         {@code true} if a workspace is open
         * @param name         name of the workspace; {@code null} if none is open
         * @param file         path of the workspace file; {@code null} if none is open
         * @param applications the applications
         * @param outputs      the folders whose files may be shown; {@code null} for none
         */
        public Status {
            outputs = outputs == null ? List.of() : List.copyOf(outputs);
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
     */
    record System(String name, List<ExternalRow> callers, List<ApplicationCard> applications,
            List<ExternalRow> externals, List<RelationRow> relations, List<Node> nodes, List<Edge> edges,
            List<ApplicationCard.FileLink> files) implements View {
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
     */
    record RelationRow(ElementRef from, ElementRef to, String via, String source) {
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
     */
    record Application(ApplicationCard card, List<AggregateRow> aggregates, List<Node> aggregateNodes,
            List<Edge> aggregateEdges, List<PartRow> parts, List<ModuleRow> modules, List<UseCaseRow> useCases,
            List<InterfaceRow> interfaces, List<TableRow> tables, List<ApplicationCard.Finding> findings,
            List<ApplicationCard.FileLink> files) implements View {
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
     */
    record Node(String id, ElementRef ref, String title, String note, String group, String style) {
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
     */
    record UseCase(ElementRef ref, ElementRef part, String kind, ElementRef input, List<Column> columns,
            List<OpenEnd> openEnds, List<Continuation> continuations, List<ElementRef> startedBy,
            List<ApplicationCard.FileLink> files) implements View {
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
     * @param useCases  use cases it takes part in, with its layer there
     * @param relations relations to other types
     * @param findings  findings about it
     * @param source    whether its source can be shown
     * @param files     images it appears in
     */
    record Type(ElementRef ref, String kind, List<RoleRow> roles, boolean editable, String layer, String module,
            ElementRef part, List<Occurrence> useCases, List<RelationOfType> relations,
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
     */
    record Interface(ElementRef ref, boolean offered, List<Operation> operations, List<ElementRef> callers,
            ElementRef target, List<ApplicationCard.FileLink> files) implements View {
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
     */
    record Settings(boolean recording, boolean quickRun, String commitMessage, String repository, String branch,
            String blocked, String file, String fingerprint, String checkouts, boolean checkoutsSet,
            String graphvizDot, String graphvizUsed, String machineFile, String intellij, String intellijUsed,
            String vscode, String vscodeUsed) implements View {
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
}
