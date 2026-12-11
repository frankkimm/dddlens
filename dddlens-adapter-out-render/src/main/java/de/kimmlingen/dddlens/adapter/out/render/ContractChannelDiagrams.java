package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ContractChannelDrawing;
import de.kimmlingen.dddlens.domain.system.SystemContracts;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The diagram of each channel of the contracts, drawn from {@link ContractChannelDrawing} so that it shows the same as
 * the web UI: the participants sending to it with their adapters, the channel with its address and messages, and the
 * participants receiving from it with their adapters, each sender with how it hands messages on and each receiver
 * with the queue or subscription it reads through; before the senders the use cases that start the paths of handovers
 * over tables, with each table between writer and reader.
 */
final class ContractChannelDiagrams {

    private final SystemModel system;
    private final SystemTexts texts;

    /**
     * Creates the diagrams of a system.
     *
     * @param system the system
     * @param texts  the texts in the language of the output
     */
    ContractChannelDiagrams(final SystemModel system, final SystemTexts texts) {
        this.system = system;
        this.texts = texts;
    }

    /**
     * The base name of the files of the diagram of a contract channel.
     *
     * @param specification the description the channel belongs to
     * @param channel       the name of the channel
     * @return e.g. {@code contract-channel-shop-events-orderevents}
     */
    static String name(final String specification, final String channel) {
        return SystemContracts.diagramName(specification, channel);
    }

    /**
     * Returns one diagram per channel of the contracts, in the order of the descriptions and their channels.
     *
     * @return the diagrams; empty without contracts
     */
    List<FrontendDiagrams.Texts> diagrams() {
        return ContractChannelDrawing.of(system).stream().map(this::diagram).toList();
    }

    private FrontendDiagrams.Texts diagram(final ContractChannelDrawing drawing) {
        final List<String> details = new ArrayList<>();
        if (drawing.address() != null) {
            details.add(texts.get("address") + ": " + drawing.address());
        }
        if (!drawing.messages().isEmpty()) {
            details.add(texts.get("messages") + ": " + String.join(", ", drawing.messages()));
        }
        final Map<String, Set<String>> adapters = adapters(drawing);
        return new FrontendDiagrams.Texts(name(drawing.specification(), drawing.channel()),
            texts.get("contractChannel") + " – " + drawing.title(), nomnoml(drawing, details, adapters),
            plantUml(drawing, details, adapters), Map.of());
    }

    /** The simple names of the adapters of each participant at the channel, in the order of the ends. */
    private static Map<String, Set<String>> adapters(final ContractChannelDrawing drawing) {
        final Map<String, Set<String>> adapters = new LinkedHashMap<>();
        for (final List<ContractChannelDrawing.End> ends : List.of(drawing.senders(), drawing.receivers())) {
            ends.forEach(end -> {
                final Set<String> names = adapters.computeIfAbsent(end.participant(), ignored -> new TreeSet<>());
                if (end.adapter() != null) {
                    names.add(simple(end.adapter()));
                }
            });
        }
        drawing.steps().stream().filter(ContractChannelDrawing.Step::toParticipant)
            .forEach(step -> adapters.computeIfAbsent(step.to(), ignored -> new TreeSet<>()));
        return adapters;
    }

    private static String nomnoml(final ContractChannelDrawing drawing, final List<String> details,
            final Map<String, Set<String>> adapters) {
        final String channel = "[<pipe> " + clean(drawing.title()) + "]";
        final Map<String, String> participants = new LinkedHashMap<>();
        adapters.forEach((participant, names) -> participants.put(participant, "[<participant> " + clean(participant)
            + (names.isEmpty() ? "" : "|" + String.join(";", names.stream().map(ContractChannelDiagrams::clean)
                .toList())) + "]"));
        final List<String> lines = new ArrayList<>(List.of("#direction: right", "#spacing: 120", "#padding: 16",
            "#.participant: fill=#D5E8D4 bold", "#.usecase: fill=#FFF2CC", channel));
        drawing.steps().forEach(step -> lines.add("[<usecase> " + clean(simple(step.from())) + "]"
            + (step.toParticipant() ? "" : " " + clean(step.table())) + " -> "
            + (step.toParticipant() ? participants.get(step.to()) : "[<usecase> " + clean(simple(step.to())) + "]")));
        if (!details.isEmpty()) {
            lines.add("[<note> " + String.join(";", details.stream().map(ContractChannelDiagrams::clean).toList())
                + "] -- " + channel);
        }
        drawing.senders().stream().map(ContractChannelDrawing.End::participant).distinct().forEach(sender -> lines.add(
            participants.get(sender) + " " + clean(String.join(", ", details(drawing.senders(), sender))) + " -> "
                + channel));
        drawing.receivers().stream().map(ContractChannelDrawing.End::participant).distinct().forEach(receiver ->
            lines.add(channel + " -> " + clean(String.join(", ", details(drawing.receivers(), receiver))) + " "
                + participants.get(receiver)));
        return String.join("\n", lines);
    }

    private static String plantUml(final ContractChannelDrawing drawing, final List<String> details,
            final Map<String, Set<String>> adapters) {
        final List<String> lines = new ArrayList<>(List.of("@startuml", "left to right direction",
            "queue \"" + quoted(drawing.title()) + "\" as channel"));
        if (!details.isEmpty()) {
            lines.add("note bottom of channel");
            details.forEach(detail -> lines.add("  " + detail));
            lines.add("end note");
        }
        final Map<String, String> aliases = new LinkedHashMap<>();
        adapters.keySet().forEach(participant -> aliases.put(participant, "p" + (aliases.size() + 1)));
        final List<String> edges = new ArrayList<>();
        drawing.senders().stream().map(ContractChannelDrawing.End::participant).distinct().forEach(sender -> {
            final List<String> kinds = details(drawing.senders(), sender);
            edges.add(aliases.get(sender) + " --> channel" + (kinds.isEmpty() ? "" : " : " + String.join(", ",
                kinds)));
        });
        drawing.receivers().stream().map(ContractChannelDrawing.End::participant).distinct().forEach(receiver -> {
            final List<String> queues = details(drawing.receivers(), receiver);
            edges.add("channel --> " + aliases.get(receiver) + (queues.isEmpty() ? "" : " : " + String.join(", ",
                queues)));
        });
        final Map<String, String> useCases = new LinkedHashMap<>();
        for (final ContractChannelDrawing.Step step : drawing.steps()) {
            final String from = useCases.computeIfAbsent(simple(step.from()), ignored -> "u" + (useCases.size() + 1));
            final String to = step.toParticipant() ? aliases.get(step.to())
                : useCases.computeIfAbsent(simple(step.to()), ignored -> "u" + (useCases.size() + 1));
            edges.add(from + " --> " + to + (step.toParticipant() ? "" : " : " + step.table()));
        }
        aliases.forEach((participant, alias) -> {
            final Set<String> names = adapters.get(participant);
            lines.add("component \"" + quoted(participant) + (names.isEmpty() ? "" : "\\n" + quoted(String.join(
                "\\n", names))) + "\" as " + alias);
        });
        useCases.forEach((useCase, alias) -> lines.add("usecase \"" + quoted(useCase) + "\" as " + alias));
        lines.addAll(edges);
        lines.add("@enduml");
        return String.join("\n", lines);
    }

    /** The details of the ends of a participant: how it hands messages on, or the queues it reads through. */
    private static List<String> details(final List<ContractChannelDrawing.End> ends, final String participant) {
        final Set<String> details = new TreeSet<>();
        ends.stream().filter(end -> end.participant().equals(participant)).forEach(end -> details.addAll(
            end.details()));
        return List.copyOf(details);
    }

    /** The simple name of a type; a nested type keeps its enclosing type, e.g. {@code Order.Line}. */
    private static String simple(final String qualified) {
        return TypeRef.of(qualified).simpleName();
    }

    /** A text without the characters nomnoml reads as structure. */
    private static String clean(final String text) {
        return text.replaceAll("[\\[\\]|;#]", "_");
    }

    private static String quoted(final String text) {
        return text.replace("\"", "'");
    }
}
