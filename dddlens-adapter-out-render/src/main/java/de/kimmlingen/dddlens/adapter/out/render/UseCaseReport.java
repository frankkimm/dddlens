package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.usecase.AccessKind;
import de.kimmlingen.dddlens.domain.usecase.Endpoint;
import de.kimmlingen.dddlens.domain.usecase.EndpointKind;
import de.kimmlingen.dddlens.domain.usecase.EntryPoint;
import de.kimmlingen.dddlens.domain.usecase.HandoverDerivation;
import de.kimmlingen.dddlens.domain.usecase.Participant;
import de.kimmlingen.dddlens.domain.usecase.Reach;
import de.kimmlingen.dddlens.domain.usecase.ReverseIndex;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import java.util.List;
import java.util.Locale;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.stream.Collectors;

/**
 * Section of the assignment report about the use cases: one row per use case with what it touches, use cases over
 * several parts in bold, and the views turned around per table, external system and channel.
 */
final class UseCaseReport {

    private UseCaseReport() {
    }

    /**
     * Appends the section about the paths of handovers over tables: per channel the triggers and the way to the use
     * case that sends; nothing without paths.
     *
     * @param paths  the paths
     * @param labels labels in the configured language
     * @param out    lines of the report
     */
    static void renderHandovers(final List<HandoverDerivation.HandoverPath> paths, final Labels labels,
            final List<String> out) {
        if (paths.isEmpty()) {
            return;
        }
        out.add("## " + labels.get("report.handovers"));
        out.add("");
        out.add(labels.get("report.handovers.intro"));
        out.add("");
        // the same steps as the pages and the web UI: triggers, each handover, the sender and its channel
        for (final HandoverDerivation.HandoverPath path : paths) {
            out.add("**" + labels.get("report.handovers.path", "`" + path.channel() + "`") + "**");
            out.add("");
            out.add("1. " + labels.get("report.handovers.triggers") + ": " + (path.triggers().isEmpty()
                ? labels.get("report.handovers.withoutTrigger")
                : String.join(", ", path.triggers().stream().map(EntryPoint::name).toList())));
            int step = 2;
            for (final HandoverDerivation.Handover handover : path.handovers().reversed()) {
                out.add(step++ + ". " + handover.writer().name() + " → `" + handover.table() + "` → "
                    + handover.reader().name());
            }
            out.add(step + ". " + path.sender().name() + " → `" + path.channel() + "`" + (path.messageTypes()
                .isEmpty() ? "" : " (" + labels.get("report.handovers.serialized", String.join(", ", path
                    .messageTypes().stream().map(type -> type.simpleName()).toList())) + ")"));
            out.add("");
        }
    }

    /**
     * Appends the section; nothing without views.
     *
     * @param views  views of the use cases
     * @param labels labels in the configured language
     * @param out    lines of the report
     */
    static void render(final List<UseCaseView> views, final Labels labels, final List<String> out) {
        if (views.isEmpty()) {
            return;
        }
        final SortedMap<String, SortedSet<String>> several = ReverseIndex.severalParts(views);
        out.add("## " + labels.get("report.useCaseViews"));
        out.add("");
        out.add(labels.get("report.useCaseViews.intro"));
        out.add("");
        out.add("| " + labels.get("report.useCaseViews.useCase") + " | " + labels.get("report.useCaseViews.kind")
            + " | " + labels.get("report.useCaseViews.input") + " | " + labels.get("report.useCaseViews.callers")
            + " | " + labels.get("report.useCaseViews.parts") + " | " + labels.get("report.aggregates") + " | "
            + labels.get("report.useCaseViews.endpoints") + " | " + labels.get("report.useCaseViews.openEnds")
            + " |");
        out.add("|---|---|---|---|---|---|---|---|");
        for (final UseCaseView view : views) {
            final String name = view.entry().name();
            final String parts = String.join(", ", view.parts());
            out.add("| " + (several.containsKey(name) ? "**" + name + "**" : name) + " | " + view.kind() + " | "
                + simple(view.input()) + " | " + list(view.participants().stream()
                    .filter(participant -> participant.reach() == Reach.CALLER).map(Participant::type)
                    .map(TypeRef::simpleName).toList())
                + " | " + (several.containsKey(name) ? "**" + parts + "**" : parts) + " | "
                + list(view.aggregates().stream().map(aggregate -> aggregate.aggregate().simpleName()
                    + access(aggregate.access())).toList())
                + " | " + list(view.endpoints().stream().map(endpoint -> endpoint(endpoint, labels)).toList()) + " | "
                + list(view.openEnds().stream().map(open -> open.at().simpleName() + " ("
                    + open.reason().name().toLowerCase(Locale.ROOT).replace('_', ' ') + ")").toList())
                + " |");
        }
        out.add("");
        index(views, EndpointKind.TABLE, "report.useCaseViews.byTable", labels, out);
        index(views, EndpointKind.EXTERNAL_SYSTEM, "report.useCaseViews.byExternal", labels, out);
        index(views, EndpointKind.CHANNEL, "report.useCaseViews.byChannel", labels, out);
    }

    private static void index(final List<UseCaseView> views, final EndpointKind kind, final String title,
            final Labels labels, final List<String> out) {
        final SortedMap<String, SortedSet<String>> index = ReverseIndex.of(views, kind);
        if (index.isEmpty()) {
            return;
        }
        out.add("### " + labels.get(title));
        out.add("");
        out.add("| " + labels.get("report.useCaseViews.endpoint") + " | " + labels.get("report.useCases") + " |");
        out.add("|---|---|");
        index.forEach((endpoint, useCases) -> out.add("| `" + endpoint + "` | " + String.join(", ", useCases)
            + " |"));
        out.add("");
    }

    private static String endpoint(final Endpoint endpoint, final Labels labels) {
        final String kind = endpoint.kind().name().toLowerCase(Locale.ROOT).replace('_', ' ');
        final String access = access(endpoint.access());
        return kind + " `" + endpoint.name() + "`" + (endpoint.configured() && !access.isEmpty()
            ? access.replace(")", ", " + labels.get("useCase.accessConfigured") + ")") : access);
    }

    private static String access(final AccessKind access) {
        return access == AccessKind.WRITE ? " (W)" : access == AccessKind.READ ? " (R)" : "";
    }

    private static String simple(final TypeRef type) {
        return type == null ? "" : type.simpleName();
    }

    private static String list(final List<String> entries) {
        return entries.stream().collect(Collectors.joining(", "));
    }
}
