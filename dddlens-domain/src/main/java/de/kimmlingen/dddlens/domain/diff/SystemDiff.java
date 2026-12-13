package de.kimmlingen.dddlens.domain.diff;

import de.kimmlingen.dddlens.domain.deployment.DeploymentComparison;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.ConceptLink;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.ContextLink;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.InterfaceLink;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.Participant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Result of comparing two system overviews: participants, connections between them and relationships of the context
 * map.
 *
 * @param from               name of the older state
 * @param to                 name of the newer state
 * @param participants       added, removed and changed participants, sorted by name
 * @param interfaceRelations added and removed connections, sorted
 * @param contextRelations   added, removed and changed relationships, sorted
 * @param conceptLinks       added and removed conceptual dependencies, sorted
 * @param deployment         differences of the deliveries per environment and application: charts, images, values
 *                           and resources
 */
public record SystemDiff(String from, String to, List<ParticipantChange> participants,
        List<InterfaceRelationChange> interfaceRelations, List<ContextRelationChange> contextRelations,
        List<ConceptLinkChange> conceptLinks, List<DeploymentComparison.Difference> deployment) {

    /**
     * Normalises the components.
     *
     * @param from               name; {@code null} becomes empty
     * @param to                 name; {@code null} becomes empty
     * @param participants       changes; {@code null} becomes empty; sorted
     * @param interfaceRelations changes; {@code null} becomes empty; sorted
     * @param contextRelations   changes; {@code null} becomes empty; sorted
     * @param conceptLinks       changes; {@code null} becomes empty; sorted
     * @param deployment         differences; {@code null} becomes empty
     */
    public SystemDiff {
        from = from == null ? "" : from;
        to = to == null ? "" : to;
        participants = participants == null ? List.of()
            : participants.stream().sorted(Comparator.comparing(ParticipantChange::name)).toList();
        interfaceRelations = interfaceRelations == null ? List.of() : interfaceRelations.stream().sorted().toList();
        contextRelations = contextRelations == null ? List.of() : contextRelations.stream().sorted().toList();
        conceptLinks = conceptLinks == null ? List.of() : conceptLinks.stream().sorted().toList();
        deployment = deployment == null ? List.of() : List.copyOf(deployment);
    }

    /**
     * Creates a comparison without differences of the deliveries.
     *
     * @param from               name of the older state
     * @param to                 name of the newer state
     * @param participants       changes of participants
     * @param interfaceRelations changes of connections
     * @param contextRelations   changes of relationships
     * @param conceptLinks       changes of conceptual dependencies
     */
    public SystemDiff(final String from, final String to, final List<ParticipantChange> participants,
            final List<InterfaceRelationChange> interfaceRelations,
            final List<ContextRelationChange> contextRelations,
            final List<ConceptLinkChange> conceptLinks) {
        this(from, to, participants, interfaceRelations, contextRelations, conceptLinks, null);
    }

    /**
     * Creates a comparison without conceptual dependencies.
     *
     * @param from               name of the older state
     * @param to                 name of the newer state
     * @param participants       changes of participants
     * @param interfaceRelations changes of connections
     * @param contextRelations   changes of relationships
     */
    public SystemDiff(final String from, final String to, final List<ParticipantChange> participants,
            final List<InterfaceRelationChange> interfaceRelations,
            final List<ContextRelationChange> contextRelations) {
        this(from, to, participants, interfaceRelations, contextRelations, null);
    }

    /**
     * Tells whether nothing changed.
     *
     * @return {@code true} without any change
     */
    public boolean empty() {
        return participants.isEmpty() && interfaceRelations.isEmpty() && contextRelations.isEmpty()
            && conceptLinks.isEmpty() && deployment.isEmpty();
    }

    /**
     * Counts all changes.
     *
     * @return the number of changed participants, connections and relationships
     */
    public int total() {
        return participants.size() + interfaceRelations.size() + contextRelations.size() + conceptLinks.size()
            + deployment.size();
    }

    /**
     * Counts the added connections between participants.
     *
     * @return the number of added connections
     */
    public int addedRelations() {
        return (int) interfaceRelations.stream().filter(InterfaceRelationChange::added).count();
    }

    /**
     * Conceptual dependency that exists only in one of two states.
     *
     * @param added {@code true} if only in the newer state
     * @param link  the dependency
     */
    public record ConceptLinkChange(boolean added, ConceptLink link) implements Comparable<ConceptLinkChange> {

        /**
         * Validates the components.
         *
         * @param added direction
         * @param link  not {@code null}
         */
        public ConceptLinkChange {
            Objects.requireNonNull(link, "link");
        }

        /**
         * Orders by the dependency, removed before added.
         *
         * @param other other change
         * @return the order
         */
        @Override
        public int compareTo(final ConceptLinkChange other) {
            final int byLink = link.compareTo(other.link);
            return byLink != 0 ? byLink : Boolean.compare(added, other.added);
        }
    }

    /**
     * Participant that was added, removed or changed its type or state.
     *
     * @param name   name
     * @param before the participant in the older state; {@code null} if added
     * @param after  the participant in the newer state; {@code null} if removed
     */
    public record ParticipantChange(String name, Participant before, Participant after) {

        /**
         * Validates the components.
         *
         * @param name   not {@code null}
         * @param before participant or {@code null}
         * @param after  participant or {@code null}; not both {@code null}
         */
        public ParticipantChange {
            Objects.requireNonNull(name, "name");
            if (before == null && after == null) {
                throw new IllegalArgumentException("a participant change needs one state: " + name);
            }
        }
    }

    /**
     * Connection that exists only in one of two states.
     *
     * @param added {@code true} if only in the newer state
     * @param link  the connection
     */
    public record InterfaceRelationChange(boolean added, InterfaceLink link)
            implements Comparable<InterfaceRelationChange> {

        /**
         * Validates the components.
         *
         * @param added direction
         * @param link  not {@code null}
         */
        public InterfaceRelationChange {
            Objects.requireNonNull(link, "link");
        }

        /**
         * Orders by the connection, removed before added.
         *
         * @param other other change
         * @return the order
         */
        @Override
        public int compareTo(final InterfaceRelationChange other) {
            final int byLink = link.compareTo(other.link);
            return byLink != 0 ? byLink : Boolean.compare(added, other.added);
        }
    }

    /**
     * Relationship of the context map that was added, removed or changed its kind or the origin of the kind.
     *
     * @param before the relationship in the older state; {@code null} if added
     * @param after  the relationship in the newer state; {@code null} if removed
     */
    public record ContextRelationChange(ContextLink before, ContextLink after)
            implements Comparable<ContextRelationChange> {

        /**
         * Validates the components.
         *
         * @param before relationship or {@code null}
         * @param after  relationship or {@code null}; not both {@code null}
         */
        public ContextRelationChange {
            if (before == null && after == null) {
                throw new IllegalArgumentException("a relationship change needs one state");
            }
        }

        /**
         * Returns the relationship in the newer state, or in the older if it was removed.
         *
         * @return the relationship
         */
        public ContextLink link() {
            return after == null ? before : after;
        }

        /**
         * Orders by downstream and upstream participant.
         *
         * @param other other change
         * @return the order
         */
        @Override
        public int compareTo(final ContextRelationChange other) {
            return link().compareTo(other.link());
        }
    }
}
