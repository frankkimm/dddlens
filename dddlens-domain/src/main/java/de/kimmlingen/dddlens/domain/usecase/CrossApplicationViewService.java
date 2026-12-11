package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.system.ChannelRelation;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Continues the views of the use cases into the other analysed applications of a workspace, through the relations of
 * the system model: a client calling interfaces of another application continues with the use cases behind the
 * called operations ({@link Certainty#CERTAIN}), or, where the operations cannot be assigned, with the use cases of
 * the offering adapter ({@link Certainty#POSSIBLE}); a named channel continues with its receivers there
 * ({@link Certainty#ASYNC}). A continued use case is shown compactly, with its aggregates and endpoints; its inner
 * participants are in its own view. The depth is limited, cycles end.
 */
public final class CrossApplicationViewService {

    /**
     * Continues the views.
     *
     * @param views  views per analysed application
     * @param system the system model of the workspace
     * @param depth  how many applications deep the views continue; 0 for not at all
     * @return the views per application with their continuations, in the same order
     */
    public Map<String, List<UseCaseView>> extend(final Map<String, List<UseCaseView>> views,
            final SystemModel system, final int depth) {
        Objects.requireNonNull(views, "views");
        Objects.requireNonNull(system, "system");
        final Map<String, List<UseCaseView>> result = new LinkedHashMap<>();
        views.forEach((application, own) -> result.put(application, own.stream()
            .map(view -> depth <= 0 ? view : view.withContinuations(continuations(application, view, views, system,
                depth, Set.of(key(application, view)))))
            .toList()));
        return result;
    }

    /**
     * Names at each channel a use case sends to the contract channel it is assigned to in the system overview: its
     * title, else its name.
     *
     * @param views  views per analysed application
     * @param system the system model of the workspace, with its contracts
     * @return the views per application, in the same order; views without assigned channel stay as they are
     */
    public Map<String, List<UseCaseView>> withContractChannels(final Map<String, List<UseCaseView>> views,
            final SystemModel system) {
        Objects.requireNonNull(views, "views");
        Objects.requireNonNull(system, "system");
        final Map<String, List<UseCaseView>> result = new LinkedHashMap<>();
        views.forEach((application, own) -> result.put(application, own.stream().map(view -> {
            if (view.endpoints().stream().noneMatch(endpoint -> endpoint.kind() == EndpointKind.CHANNEL)) {
                return view;
            }
            return view.withEndpoints(view.endpoints().stream().map(endpoint -> endpoint.kind()
                != EndpointKind.CHANNEL ? endpoint : endpoint.withContractChannel(system.contracts()
                    .assignment(application, endpoint.name())
                    .map(assignment -> system.contracts().channel(assignment.specification(),
                        assignment.contractChannel()).map(channel -> channel.title())
                        .filter(title -> title != null && !title.isBlank()).orElse(assignment.contractChannel()))
                    .orElse(null)))
                .toList());
        }).toList()));
        return result;
    }

    private List<Continuation> continuations(final String application, final UseCaseView view,
            final Map<String, List<UseCaseView>> views, final SystemModel system, final int depth,
            final Set<String> visited) {
        final List<Continuation> continuations = new ArrayList<>();
        for (final Endpoint endpoint : view.endpoints()) {
            if (endpoint.kind() == EndpointKind.EXTERNAL_SYSTEM) {
                for (final InterfaceRelation relation : system.interfaceRelations()) {
                    if (relation.from().participant().equals(application) && relation.from().type() != null
                        && relation.from().type().simpleName().equals(endpoint.name())
                        && views.containsKey(relation.to().participant())) {
                        called(relation, views.get(relation.to().participant())).ifPresent(called -> continuations
                            .add(continuation(relation.to().participant(), endpoint.name(), called, views, system,
                                depth, visited)));
                    }
                }
            } else if (endpoint.kind() == EndpointKind.CHANNEL) {
                for (final ChannelRelation relation : system.channelRelations()) {
                    if (relation.from().equals(application) && on(system, application, endpoint.name(), relation)
                        && views.containsKey(relation.to())) {
                        final List<UseCaseView> receivers = views.get(relation.to()).stream()
                            .filter(candidate -> candidate.entry().kind() == EntryKind.MESSAGE_RECEIVER
                                && channels(candidate).stream().anyMatch(name -> on(system, relation.to(), name,
                                    relation)))
                            .toList();
                        if (!receivers.isEmpty()) {
                            continuations.add(continuation(relation.to(), relation.channel(),
                                new Called(Certainty.ASYNC, receivers), views, system, depth, visited));
                        }
                    }
                }
            }
        }
        return continuations;
    }

    private Continuation continuation(final String target, final String via, final Called called,
            final Map<String, List<UseCaseView>> views, final SystemModel system, final int depth,
            final Set<String> visited) {
        final List<UseCaseView> compact = new ArrayList<>();
        for (final UseCaseView view : called.views()) {
            final String key = key(target, view);
            final List<Continuation> further;
            if (depth > 1 && !visited.contains(key)) {
                final Set<String> next = new HashSet<>(visited);
                next.add(key);
                further = continuations(target, view, views, system, depth - 1, next);
            } else {
                further = List.of();
            }
            compact.add(new UseCaseView(view.entry(), view.input(), view.kind(), null, null, view.aggregates(),
                view.endpoints(), null, further));
        }
        return new Continuation(target, via, called.certainty(), compact);
    }

    /**
     * The use cases behind the operations a relation calls; empty if no use case of the offering adapter is known.
     */
    private static java.util.Optional<Called> called(final InterfaceRelation relation,
            final List<UseCaseView> targets) {
        final Set<String> operations = relation.source() instanceof InterfaceRelation.Derived derived
            ? derived.matches().stream().map(InterfaceRelation.OperationMatch::offeredOperation)
                .collect(Collectors.toSet())
            : Set.of();
        List<UseCaseView> offering = targets.stream()
            .filter(view -> view.participants().stream().anyMatch(participant -> participant.reach() == Reach.CALLER
                && (relation.to().type() == null || participant.type().equals(relation.to().type()))))
            .toList();
        if (offering.isEmpty() && !operations.isEmpty()) {
            // The relation may name an interface the callers implement, e.g. a generated API; the called operations
            // then name the use cases.
            offering = targets.stream()
                .filter(view -> view.entry().operations().stream().anyMatch(operations::contains))
                .toList();
        }
        if (offering.isEmpty()) {
            return java.util.Optional.empty();
        }
        final List<UseCaseView> certain = offering.stream()
            .filter(view -> view.entry().operations().stream().anyMatch(operations::contains)).toList();
        return java.util.Optional.of(certain.isEmpty() ? new Called(Certainty.POSSIBLE, offering)
            : new Called(Certainty.CERTAIN, certain));
    }

    /**
     * Whether a channel of an application is one end of a relation: by the contract channel it is assigned to, or
     * else by its name.
     */
    private static boolean on(final SystemModel system, final String application, final String channel,
            final ChannelRelation relation) {
        if (relation.contractChannel() == null) {
            return channel.equals(relation.channel());
        }
        return system.contracts().assignment(application, channel).filter(assignment -> relation.contractChannel()
            .equals(assignment.specification() + "#" + assignment.contractChannel())).isPresent();
    }

    private static Set<String> channels(final UseCaseView view) {
        return view.entry().channel() == null ? Set.of()
            : Arrays.stream(view.entry().channel().split(",")).map(String::strip).collect(Collectors.toSet());
    }

    private static String key(final String application, final UseCaseView view) {
        return application + "#" + view.entry().type().qualifiedName();
    }

    /**
     * Use cases reached and how certain.
     */
    private record Called(Certainty certainty, List<UseCaseView> views) {
    }
}
