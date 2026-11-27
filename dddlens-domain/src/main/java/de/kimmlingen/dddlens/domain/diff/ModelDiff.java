package de.kimmlingen.dddlens.domain.diff;

import de.kimmlingen.dddlens.domain.export.ExportedFinding;
import java.util.List;
import java.util.Objects;

/**
 * Result of comparing two model exports: the changes per group, sorted, and whether each group could be compared.
 *
 * @param from             the older state
 * @param to               the newer state
 * @param fromBasePackage  base package of the older export
 * @param toBasePackage    base package of the newer export
 * @param types            changed types, sorted by name
 * @param relations        added and removed relations, sorted
 * @param edges            added and removed elements at the edges, sorted
 * @param edgesState       whether the edges from the section of the export could be compared
 * @param placementState   whether layer and module could be compared
 * @param findings         new and resolved findings, sorted
 */
public record ModelDiff(StateInfo from, StateInfo to, String fromBasePackage, String toBasePackage,
        List<TypeChange> types, List<RelationChange> relations, List<EdgeChange> edges, GroupState edgesState,
        GroupState placementState, List<FindingChange> findings) {

    /**
     * Validates and normalises the components.
     *
     * @param from            not {@code null}
     * @param to              not {@code null}
     * @param fromBasePackage base package; {@code null} becomes empty
     * @param toBasePackage   base package; {@code null} becomes empty
     * @param types           changes; {@code null} becomes empty
     * @param relations       changes; {@code null} becomes empty; sorted
     * @param edges           changes; {@code null} becomes empty; sorted
     * @param edgesState      {@code null} becomes compared
     * @param placementState  {@code null} becomes compared
     * @param findings        changes; {@code null} becomes empty; sorted
     */
    public ModelDiff {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        fromBasePackage = fromBasePackage == null ? "" : fromBasePackage;
        toBasePackage = toBasePackage == null ? "" : toBasePackage;
        types = types == null ? List.of() : List.copyOf(types);
        relations = relations == null ? List.of() : relations.stream().sorted().toList();
        edges = edges == null ? List.of() : edges.stream().sorted().toList();
        edgesState = edgesState == null ? GroupState.COMPARED : edgesState;
        placementState = placementState == null ? GroupState.COMPARED : placementState;
        findings = findings == null ? List.of() : findings.stream().sorted().toList();
    }

    /**
     * Tells whether both exports belong to the same application, judged by the base package.
     *
     * @return {@code true} if the base packages agree
     */
    public boolean sameApplication() {
        return fromBasePackage.equals(toBasePackage);
    }

    /**
     * Tells whether nothing changed.
     *
     * @return {@code true} without any change
     */
    public boolean empty() {
        return types.isEmpty() && relations.isEmpty() && edges.isEmpty() && findings.isEmpty();
    }

    /**
     * Returns the type changes of one kind.
     *
     * @param kind the kind
     * @return the changes, sorted by name
     */
    public List<TypeChange> types(final ChangeKind kind) {
        return types.stream().filter(change -> change.is(kind)).toList();
    }

    /**
     * Counts the changes per group.
     *
     * @return the summary
     */
    public DiffSummary summary() {
        final List<FindingChange> added = findings.stream().filter(FindingChange::added).toList();
        return new DiffSummary(count(ChangeKind.ADDED), count(ChangeKind.REMOVED), count(ChangeKind.MOVED),
            count(ChangeKind.ROLE_CHANGED), count(ChangeKind.DETAILS_CHANGED), count(ChangeKind.ASSIGNMENT_CHANGED),
            count(ChangeKind.PLACEMENT_CHANGED), (int) relations.stream().filter(RelationChange::added).count(),
            (int) relations.stream().filter(change -> !change.added()).count(),
            (int) edges.stream().filter(EdgeChange::added).count(),
            (int) edges.stream().filter(change -> !change.added()).count(), added.size(),
            findings.size() - added.size(),
            (int) added.stream().filter(change -> ExportedFinding.UNASSIGNED.equals(change.finding().category()))
                .count(),
            (int) added.stream().filter(change -> ExportedFinding.ERROR.equals(change.finding().severity())).count());
    }

    private int count(final ChangeKind kind) {
        return (int) types.stream().filter(change -> change.is(kind)).count();
    }
}
