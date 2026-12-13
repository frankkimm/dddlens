package de.kimmlingen.dddlens.application.exploration.service;

import de.kimmlingen.dddlens.domain.export.ExportedEdges;
import de.kimmlingen.dddlens.domain.export.ExportedRelation;
import de.kimmlingen.dddlens.domain.export.ExportedViews;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * What follows when a performer performs a step: the use cases it is or starts, the outbound ports and adapters they
 * reach, and the tables, systems and channels at their end, taken from the views of the use cases.
 *
 * @param performer qualified name of the performing class
 * @param useCases  qualified names of the entries of the use cases
 * @param ports     qualified names of the outbound ports they reach
 * @param adapters  qualified names of the outbound adapters, e.g. clients, behind them
 * @param endpoints tables, external systems and channels they reach
 */
record StepConsequence(String performer, List<String> useCases, List<String> ports, List<String> adapters,
        List<ExportedViews.Endpoint> endpoints) {

    /**
     * Validates the components and copies the lists.
     *
     * @param performer not {@code null}
     * @param useCases  {@code null} becomes empty
     * @param ports     {@code null} becomes empty
     * @param adapters  {@code null} becomes empty
     * @param endpoints {@code null} becomes empty
     */
    StepConsequence {
        Objects.requireNonNull(performer, "performer");
        useCases = useCases == null ? List.of() : List.copyOf(useCases);
        ports = ports == null ? List.of() : List.copyOf(ports);
        adapters = adapters == null ? List.of() : List.copyOf(adapters);
        endpoints = endpoints == null ? List.of() : List.copyOf(endpoints);
    }

    /**
     * Follows a performer into the use cases: a use case counts if the performer is its entry, calls it as inbound
     * adapter, or implements it.
     *
     * @param performer qualified name of the performing class
     * @param useCases  the views of the use cases of its application
     * @return what follows; without use cases all lists are empty
     */
    static StepConsequence of(final String performer, final List<ExportedViews.UseCase> useCases) {
        final Set<String> entries = new LinkedHashSet<>();
        final Set<String> ports = new LinkedHashSet<>();
        final Set<String> adapters = new LinkedHashSet<>();
        final Set<ExportedViews.Endpoint> endpoints = new LinkedHashSet<>();
        for (final ExportedViews.UseCase useCase : useCases == null ? List.<ExportedViews.UseCase>of() : useCases) {
            if (!reaches(performer, useCase)) {
                continue;
            }
            entries.add(useCase.entry());
            for (final ExportedViews.Participant participant : useCase.participants()) {
                if ("OUTBOUND_PORT".equals(participant.layer())) {
                    ports.add(participant.type());
                } else if ("OUTBOUND_ADAPTER".equals(participant.layer())) {
                    adapters.add(participant.type());
                }
            }
            endpoints.addAll(useCase.endpoints());
        }
        return new StepConsequence(performer, new ArrayList<>(entries), new ArrayList<>(ports),
            new ArrayList<>(adapters), new ArrayList<>(endpoints));
    }

    /**
     * Follows a performer into the use cases and, over the relations of its own code, into the ports it uses. A use
     * case implemented by several classes, e.g. one interface for all steps, names the ports of all of them; the
     * relations name only those of this performer. Adapters are those implementing the reached ports, the systems at
     * the end the clients they use; the other ends of the use cases count only if the use cases reach no port
     * beyond those of the performer. Without reached ports it is the result of {@link #of(String, List)}. The
     * channels the code of the performer sends on end the chain as well, as the clients do.
     *
     * @param performer qualified name of the performing class
     * @param useCases  the views of the use cases of its application
     * @param relations the relations between the types of its application
     * @param edges     the adapters of its application
     * @param sent      the channels the code of the performer sends on
     * @return what follows
     */
    static StepConsequence of(final String performer, final List<ExportedViews.UseCase> useCases,
            final Collection<ExportedRelation> relations, final ExportedEdges edges, final List<String> sent) {
        final StepConsequence wide = withChannels(of(performer, useCases), sent);
        final Set<String> portTypes = new HashSet<>();
        edges.outbound().forEach(outbound -> portTypes.addAll(outbound.ports()));
        (useCases == null ? List.<ExportedViews.UseCase>of() : useCases).forEach(useCase -> useCase.participants()
            .stream().filter(participant -> "OUTBOUND_PORT".equals(participant.layer()))
            .forEach(participant -> portTypes.add(participant.type())));
        final Set<String> ports = ports(performer, relations, portTypes);
        if (ports.isEmpty()) {
            return wide;
        }
        final Set<String> adapters = new LinkedHashSet<>();
        final Set<String> clients = new LinkedHashSet<>();
        for (final ExportedEdges.Outbound outbound : edges.outbound()) {
            if (outbound.ports().stream().anyMatch(ports::contains)) {
                adapters.add(outbound.type());
                outbound.clients().forEach(client -> clients.add(simple(client.type())));
            }
        }
        final Set<ExportedViews.Endpoint> endpoints = new LinkedHashSet<>();
        final boolean own = ports.containsAll(wide.ports());
        wide.endpoints().stream().filter(endpoint -> own || clients.contains(endpoint.name())).forEach(endpoints::add);
        clients.stream().filter(client -> endpoints.stream().noneMatch(endpoint -> endpoint.name().equals(client)))
            .forEach(client -> endpoints.add(new ExportedViews.Endpoint("EXTERNAL_SYSTEM", client, null, "UNKNOWN",
                null)));
        return withChannels(new StepConsequence(performer, wide.useCases(), new ArrayList<>(ports),
            new ArrayList<>(adapters), new ArrayList<>(endpoints)), sent);
    }

    /** Adds the channels the performer sends on as ends, unless the use cases name them already. */
    private static StepConsequence withChannels(final StepConsequence consequence, final List<String> sent) {
        final Set<ExportedViews.Endpoint> endpoints = new LinkedHashSet<>(consequence.endpoints());
        (sent == null ? List.<String>of() : sent).stream().filter(channel -> endpoints.stream().noneMatch(endpoint
            -> "CHANNEL".equals(endpoint.kind()) && endpoint.name().equals(channel))).forEach(channel -> endpoints
                .add(new ExportedViews.Endpoint("CHANNEL", channel, null, "SEND", null)));
        return new StepConsequence(consequence.performer(), consequence.useCases(), consequence.ports(),
            consequence.adapters(), new ArrayList<>(endpoints));
    }

    /** The ports the code of a performer uses, directly or through further types of its own; ports end the way. */
    private static Set<String> ports(final String performer, final Collection<ExportedRelation> relations,
            final Set<String> portTypes) {
        final Set<String> ports = new LinkedHashSet<>();
        final Set<String> seen = new HashSet<>(List.of(performer));
        final Deque<String> open = new ArrayDeque<>(List.of(performer));
        while (!open.isEmpty()) {
            final String from = open.pop();
            for (final ExportedRelation relation : relations) {
                if (!relation.from().equals(from) || "IMPLEMENTS".equals(relation.kind()) || !seen.add(relation.to())) {
                    continue;
                }
                if (portTypes.contains(relation.to())) {
                    ports.add(relation.to());
                } else {
                    open.add(relation.to());
                }
            }
        }
        return ports;
    }

    private static String simple(final String type) {
        return type.substring(type.lastIndexOf('.') + 1);
    }

    private static boolean reaches(final String performer, final ExportedViews.UseCase useCase) {
        return useCase.entry().equals(performer) || useCase.participants().stream().anyMatch(participant ->
            participant.type().equals(performer) && ("INBOUND_ADAPTER".equals(participant.layer())
                || "APPLICATION".equals(participant.layer()) && "DIRECT".equals(participant.reach())));
    }
}
