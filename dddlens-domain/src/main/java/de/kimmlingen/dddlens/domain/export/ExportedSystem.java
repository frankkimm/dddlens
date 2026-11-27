package de.kimmlingen.dddlens.domain.export;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Content of the export of a system overview ({@code system.json}) as read back.
 *
 * @param label              name of the state for messages and reports
 * @param formatVersion      version of the format
 * @param participants       applications and external systems, sorted by name
 * @param interfaceRelations connections between participants, sorted
 * @param contextRelations   relationships of the context map, sorted
 * @param conceptLinks       conceptual dependencies between systems, sorted
 */
public record ExportedSystem(String label, int formatVersion, List<Participant> participants,
        List<InterfaceLink> interfaceRelations, List<ContextLink> contextRelations, List<ConceptLink> conceptLinks) {

    /**
     * Validates and normalises the components.
     *
     * @param label              not blank
     * @param formatVersion      at least {@code 1}
     * @param participants       participants; {@code null} becomes empty
     * @param interfaceRelations connections; {@code null} becomes empty
     * @param contextRelations   relationships; {@code null} becomes empty
     * @param conceptLinks       conceptual dependencies; {@code null} becomes empty
     */
    public ExportedSystem {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("label must not be blank");
        }
        if (formatVersion < 1) {
            throw new IllegalArgumentException("formatVersion must be at least 1: " + formatVersion);
        }
        participants = participants == null ? List.of()
            : participants.stream().sorted(Comparator.comparing(Participant::name)).toList();
        interfaceRelations = interfaceRelations == null ? List.of() : interfaceRelations.stream().sorted().toList();
        contextRelations = contextRelations == null ? List.of() : contextRelations.stream().sorted().toList();
        conceptLinks = conceptLinks == null ? List.of() : conceptLinks.stream().sorted().toList();
    }

    /**
     * Creates an export without conceptual dependencies.
     *
     * @param label              label
     * @param formatVersion      format version
     * @param participants       participants
     * @param interfaceRelations connections
     * @param contextRelations   relationships
     */
    public ExportedSystem(final String label, final int formatVersion, final List<Participant> participants,
            final List<InterfaceLink> interfaceRelations, final List<ContextLink> contextRelations) {
        this(label, formatVersion, participants, interfaceRelations, contextRelations, null);
    }

    /**
     * Conceptual dependency: an application, or one of its bounded contexts, uses concepts of another system.
     *
     * @param from          using application
     * @param fromPartition using bounded context; empty for the application as a whole
     * @param to            owner of the concepts
     * @param concepts      the concepts, joined by comma
     */
    public record ConceptLink(String from, String fromPartition, String to, String concepts)
            implements Comparable<ConceptLink> {

        /**
         * Normalises the components.
         *
         * @param from          not {@code null}
         * @param fromPartition part; {@code null} becomes empty
         * @param to            not {@code null}
         * @param concepts      concepts; {@code null} becomes empty
         */
        public ConceptLink {
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(to, "to");
            fromPartition = fromPartition == null ? "" : fromPartition;
            concepts = concepts == null ? "" : concepts;
        }

        /**
         * Orders by using application and bounded context and the owner.
         *
         * @param other other dependency
         * @return the order
         */
        @Override
        public int compareTo(final ConceptLink other) {
            return Comparator.comparing(ConceptLink::from).thenComparing(ConceptLink::fromPartition)
                .thenComparing(ConceptLink::to).compare(this, other);
        }
    }

    /**
     * Application or external system of the overview.
     *
     * @param name  name
     * @param type  {@code application} or {@code external}
     * @param state for an application {@code analysed} or {@code not-analysed}, for an external system its kind
     */
    public record Participant(String name, String type, String state) {

        /**
         * Validates and normalises the components.
         *
         * @param name  not {@code null}
         * @param type  type; {@code null} becomes empty
         * @param state state; {@code null} becomes empty
         */
        public Participant {
            Objects.requireNonNull(name, "name");
            type = type == null ? "" : type;
            state = state == null ? "" : state;
        }

        /**
         * Describes type and state, e.g. {@code application, analysed}.
         *
         * @return the description
         */
        public String describe() {
            return state.isEmpty() ? type : type + ", " + state;
        }
    }

    /**
     * Connection from a client of one participant to an interface of another.
     *
     * @param from      calling participant
     * @param to        called participant
     * @param interfaceType qualified name of the called interface; {@code null} if not known
     * @param client    qualified name of the client; {@code null} if not known
     * @param source    {@code derived} or {@code declared}
     */
    public record InterfaceLink(String from, String to, String interfaceType, String client, String source)
            implements Comparable<InterfaceLink> {

        private static final Comparator<String> TEXT = Comparator.nullsFirst(Comparator.naturalOrder());

        private static final Comparator<InterfaceLink> ORDER = Comparator.comparing(InterfaceLink::from)
            .thenComparing(InterfaceLink::to).thenComparing(InterfaceLink::interfaceType, TEXT)
            .thenComparing(InterfaceLink::client, TEXT).thenComparing(InterfaceLink::source);

        /**
         * Validates and normalises the components.
         *
         * @param from          not {@code null}
         * @param to            not {@code null}
         * @param interfaceType interface or {@code null}
         * @param client        client or {@code null}
         * @param source        source; {@code null} becomes empty
         */
        public InterfaceLink {
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(to, "to");
            source = source == null ? "" : source;
        }

        /**
         * Returns the identity of the connection: ends, interface and client, without the source.
         *
         * @return the key
         */
        public InterfaceLink key() {
            return new InterfaceLink(from, to, interfaceType, client, "");
        }

        /**
         * Orders by the ends, the interface, the client and the source.
         *
         * @param other other connection
         * @return the order
         */
        @Override
        public int compareTo(final InterfaceLink other) {
            return ORDER.compare(this, other);
        }
    }

    /**
     * Relationship of the context map.
     *
     * @param downstream downstream participant
     * @param upstream   upstream participant
     * @param kind       kind, e.g. {@code conformist}; {@code null} if none
     * @param kindOrigin {@code declared}, {@code suggested} or {@code none}
     */
    public record ContextLink(String downstream, String upstream, String kind, String kindOrigin)
            implements Comparable<ContextLink> {

        private static final Comparator<ContextLink> ORDER = Comparator.comparing(ContextLink::downstream)
            .thenComparing(ContextLink::upstream);

        /**
         * Validates and normalises the components.
         *
         * @param downstream not {@code null}
         * @param upstream   not {@code null}
         * @param kind       kind; blank becomes {@code null}
         * @param kindOrigin origin; {@code null} becomes {@code none}
         */
        public ContextLink {
            Objects.requireNonNull(downstream, "downstream");
            Objects.requireNonNull(upstream, "upstream");
            kind = kind == null || kind.isBlank() ? null : kind;
            kindOrigin = kindOrigin == null || kindOrigin.isBlank() ? "none" : kindOrigin;
        }

        /**
         * Describes the kind with its origin, e.g. {@code conformist (declared)}.
         *
         * @return the description; {@code –} without kind
         */
        public String describeKind() {
            return kind == null ? "–" : kind + " (" + kindOrigin + ")";
        }

        /**
         * Orders by downstream and upstream participant.
         *
         * @param other other relationship
         * @return the order
         */
        @Override
        public int compareTo(final ContextLink other) {
            return ORDER.compare(this, other);
        }
    }
}
