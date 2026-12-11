package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.model.PartRef;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Everything a use case touches: its entry and callers, the participants per layer, the aggregates with their access,
 * the endpoints, the open ends and, in a workspace, the continuations in other applications.
 *
 * @param entry         where the view starts
 * @param input         command or query of the use case; {@code null} if none
 * @param kind          reading or writing
 * @param participants  participants, sorted by layer and name
 * @param edges         calls, sorted
 * @param aggregates    touched aggregates, sorted
 * @param endpoints     endpoints, sorted
 * @param openEnds      open ends, sorted
 * @param continuations continuations in other applications
 * @param steps         the calls that make the edges between types, with method and line, sorted
 */
public record UseCaseView(EntryPoint entry, TypeRef input, AccessKind kind, List<Participant> participants,
        List<CallEdge> edges, List<AggregateAccess> aggregates, List<Endpoint> endpoints, List<OpenEnd> openEnds,
        List<Continuation> continuations, List<CallStep> steps) {

    /**
     * Validates the components and copies the lists.
     *
     * @param entry         entry; required
     * @param input         input or {@code null}
     * @param kind          kind; required
     * @param participants  participants or {@code null}
     * @param edges         edges or {@code null}
     * @param aggregates    aggregates or {@code null}
     * @param endpoints     endpoints or {@code null}
     * @param openEnds      open ends or {@code null}
     * @param continuations continuations or {@code null}
     * @param steps         steps or {@code null}
     */
    public UseCaseView {
        Objects.requireNonNull(entry, "entry");
        Objects.requireNonNull(kind, "kind");
        participants = participants == null ? List.of() : List.copyOf(participants);
        edges = edges == null ? List.of() : List.copyOf(edges);
        aggregates = aggregates == null ? List.of() : List.copyOf(aggregates);
        endpoints = endpoints == null ? List.of() : List.copyOf(endpoints);
        openEnds = openEnds == null ? List.of() : List.copyOf(openEnds);
        continuations = continuations == null ? List.of() : List.copyOf(continuations);
        steps = steps == null ? List.of() : List.copyOf(steps);
    }

    /**
     * Creates a view without steps.
     *
     * @param entry         entry; required
     * @param input         input or {@code null}
     * @param kind          kind; required
     * @param participants  participants or {@code null}
     * @param edges         edges or {@code null}
     * @param aggregates    aggregates or {@code null}
     * @param endpoints     endpoints or {@code null}
     * @param openEnds      open ends or {@code null}
     * @param continuations continuations or {@code null}
     */
    public UseCaseView(final EntryPoint entry, final TypeRef input, final AccessKind kind,
            final List<Participant> participants, final List<CallEdge> edges, final List<AggregateAccess> aggregates,
            final List<Endpoint> endpoints, final List<OpenEnd> openEnds, final List<Continuation> continuations) {
        this(entry, input, kind, participants, edges, aggregates, endpoints, openEnds, continuations, null);
    }

    /**
     * Returns the same view with other continuations.
     *
     * @param others the continuations
     * @return the view
     */
    public UseCaseView withContinuations(final List<Continuation> others) {
        return new UseCaseView(entry, input, kind, participants, edges, aggregates, endpoints, openEnds, others,
            steps);
    }

    /**
     * Returns the same view with other endpoints.
     *
     * @param others the endpoints
     * @return the view
     */
    public UseCaseView withEndpoints(final List<Endpoint> others) {
        return new UseCaseView(entry, input, kind, participants, edges, aggregates, others, openEnds, continuations,
            steps);
    }

    /**
     * Returns the participants of a layer.
     *
     * @param layer the layer
     * @return the participants in the order of the view
     */
    public List<Participant> in(final ViewLayer layer) {
        return participants.stream().filter(participant -> participant.layer() == layer).toList();
    }

    /**
     * Returns the parts of a partitioned application the view touches.
     *
     * @return the names of the parts, sorted; empty without partitioning
     */
    public Set<String> parts() {
        return participants.stream().map(Participant::part).filter(Objects::nonNull).map(PartRef::name)
            .collect(Collectors.toCollection(TreeSet::new));
    }
}
