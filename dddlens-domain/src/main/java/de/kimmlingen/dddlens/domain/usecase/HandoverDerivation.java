package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

/**
 * Handovers over tables between the use cases of an application, and the paths they form to the channels the
 * application sends to.
 *
 * <p>A table is a handover from use case A to use case B when A adds entries to it, B reads and consumes them (deletes
 * or marks them) and B writes on, into a further table or to a channel. A table of an aggregate B writes is no
 * handover: it holds the state of the aggregate, not a queue. The configuration may switch the detection on or off
 * for a table; switched on, the table counts whenever A writes it and B reads it, regardless of the aggregate and
 * of consuming.</p>
 *
 * <p>The paths are built backwards from each channel: the use case that sends, the use cases that hand over to it,
 * and so on. The first use cases of a path, not reached by a handover themselves, are its triggers. A path that
 * returns to a use case already on it is reported and ends there.</p>
 */
public final class HandoverDerivation {

    /**
     * A table between a use case that adds entries and one that reads them.
     *
     * @param table  name of the table
     * @param writer the use case that adds the entries
     * @param reader the use case that reads them and writes on
     */
    public record Handover(String table, EntryPoint writer, EntryPoint reader) {

        /**
         * Validates the components.
         *
         * @param table  table; required
         * @param writer writer; required
         * @param reader reader; required
         */
        public Handover {
            Objects.requireNonNull(table, "table");
            Objects.requireNonNull(writer, "writer");
            Objects.requireNonNull(reader, "reader");
        }
    }

    /**
     * The handovers that lead to a channel, from the triggers to the use case that sends.
     *
     * @param channel   name of the channel
     * @param sender    the use case that sends to the channel
     * @param handovers the handovers of the path, from the sender backwards
     * @param triggers  the use cases the path starts at, not reached by a handover themselves; empty if the path
     *                  only runs in a circle
     * @param messageTypes own types the writers of the path serialise before they write the tables; the messages
     *                     the channel carries, when the sender itself only passes on text
     */
    public record HandoverPath(String channel, EntryPoint sender, List<Handover> handovers,
            List<EntryPoint> triggers, List<TypeRef> messageTypes) {

        /**
         * Validates the components and copies the lists.
         *
         * @param channel      channel; required
         * @param sender       sender; required
         * @param handovers    handovers; {@code null} becomes empty
         * @param triggers     triggers; {@code null} becomes empty
         * @param messageTypes serialised types; {@code null} becomes empty
         */
        public HandoverPath {
            Objects.requireNonNull(channel, "channel");
            Objects.requireNonNull(sender, "sender");
            handovers = handovers == null ? List.of() : List.copyOf(handovers);
            triggers = triggers == null ? List.of() : List.copyOf(triggers);
            messageTypes = messageTypes == null ? List.of() : List.copyOf(messageTypes);
        }

        /**
         * Creates a path without serialised types.
         *
         * @param channel   channel; required
         * @param sender    sender; required
         * @param handovers handovers
         * @param triggers  triggers
         */
        public HandoverPath(final String channel, final EntryPoint sender, final List<Handover> handovers,
                final List<EntryPoint> triggers) {
            this(channel, sender, handovers, triggers, null);
        }

        /**
         * The tables of the path, in the order of its handovers.
         *
         * @return names of the tables, without repetition
         */
        public List<String> tables() {
            return handovers.stream().map(Handover::table).distinct().toList();
        }
    }

    /**
     * What the derivation found.
     *
     * @param handovers all handovers of the application
     * @param paths     paths to the channels, one per channel and sending use case with at least one handover
     * @param findings  paths that return to a use case already on them
     */
    public record Result(List<Handover> handovers, List<HandoverPath> paths, List<Finding> findings) {

        /**
         * Copies the lists.
         *
         * @param handovers handovers; {@code null} becomes empty
         * @param paths     paths; {@code null} becomes empty
         * @param findings  findings; {@code null} becomes empty
         */
        public Result {
            handovers = handovers == null ? List.of() : List.copyOf(handovers);
            paths = paths == null ? List.of() : List.copyOf(paths);
            findings = findings == null ? List.of() : List.copyOf(findings);
        }

        /**
         * Nothing found.
         *
         * @return an empty result
         */
        public static Result none() {
            return new Result(null, null, null);
        }
    }

    private static final Comparator<EntryPoint> ENTRIES = Comparator
        .comparing((EntryPoint entry) -> entry.type().qualifiedName())
        .thenComparing(entry -> Objects.toString(entry.channel(), ""));

    /**
     * Derives the handovers and their paths.
     *
     * @param views      the views of the use cases of one application
     * @param aggregates the aggregate each table belongs to, as far as known
     * @param configured tables the configuration switches on ({@code true}) or off ({@code false}) as handovers
     * @return handovers, paths and findings
     */
    public Result derive(final List<UseCaseView> views, final Map<String, TypeRef> aggregates,
            final Map<String, Boolean> configured) {
        return derive(views, aggregates, configured, true);
    }

    /**
     * Derives the handovers and their paths, or only those over the tables the configuration switches on.
     *
     * @param views      the views of the use cases of one application
     * @param aggregates the aggregate each table belongs to, as far as known
     * @param configured tables the configuration switches on ({@code true}) or off ({@code false}) as handovers
     * @param automatic  {@code false} to consider only the tables switched on, e.g. when the convention is off
     * @return handovers, paths and findings
     */
    public Result derive(final List<UseCaseView> views, final Map<String, TypeRef> aggregates,
            final Map<String, Boolean> configured, final boolean automatic) {
        return derive(views, aggregates, configured, automatic, view -> List.of());
    }

    /**
     * Derives the handovers and their paths with the types the writers of each path serialise.
     *
     * @param views      the views of the use cases of one application
     * @param aggregates the aggregate each table belongs to, as far as known
     * @param configured tables the configuration switches on ({@code true}) or off ({@code false}) as handovers
     * @param automatic  {@code false} to consider only the tables switched on, e.g. when the convention is off
     * @param serialized the own types a use case serialises
     * @return handovers, paths and findings
     */
    public Result derive(final List<UseCaseView> views, final Map<String, TypeRef> aggregates,
            final Map<String, Boolean> configured, final boolean automatic,
            final Function<UseCaseView, List<TypeRef>> serialized) {
        final Map<EntryPoint, List<TypeRef>> serializedBy = new LinkedHashMap<>();
        views.forEach(view -> serializedBy.put(view.entry(), serialized.apply(view)));
        final List<UseCaseView> sorted = views.stream().sorted(Comparator.comparing(UseCaseView::entry, ENTRIES))
            .toList();
        final List<Handover> handovers = new ArrayList<>();
        for (final UseCaseView reader : sorted) {
            for (final Endpoint read : tables(reader)) {
                final Boolean switched = configured.get(read.name());
                if (Boolean.FALSE.equals(switched) || switched == null && !automatic
                    || !reads(read, switched != null)
                    || !writesOn(reader, read.name())
                    || switched == null && writtenAggregate(reader, aggregates.get(read.name()))) {
                    continue;
                }
                for (final UseCaseView writer : sorted) {
                    if (writer.entry().equals(reader.entry())) {
                        continue;
                    }
                    tables(writer).stream().filter(written -> written.name().equals(read.name()))
                        .filter(written -> adds(written, switched != null)).findFirst()
                        .ifPresent(written -> handovers.add(new Handover(read.name(), writer.entry(),
                            reader.entry())));
                }
            }
        }
        final List<HandoverPath> paths = new ArrayList<>();
        final List<Finding> findings = new ArrayList<>();
        for (final UseCaseView sender : sorted) {
            final List<String> channels = sender.endpoints().stream()
                .filter(endpoint -> endpoint.kind() == EndpointKind.CHANNEL).map(Endpoint::name).distinct()
                .sorted().toList();
            if (channels.isEmpty() || handovers.stream().noneMatch(h -> h.reader().equals(sender.entry()))) {
                continue;
            }
            for (final String channel : channels) {
                path(channel, sender.entry(), handovers, serializedBy, paths, findings);
            }
        }
        return new Result(handovers, paths, findings);
    }

    /**
     * Follows the handovers backwards from the sender, breadth first; a handover whose writer is already on the way
     * to it closes a circle, is reported and not followed.
     */
    private static void path(final String channel, final EntryPoint sender, final List<Handover> handovers,
            final Map<EntryPoint, List<TypeRef>> serializedBy, final List<HandoverPath> paths,
            final List<Finding> findings) {
        final List<Handover> used = new ArrayList<>();
        final Set<EntryPoint> reached = new LinkedHashSet<>(List.of(sender));
        final Map<EntryPoint, List<EntryPoint>> ways = new LinkedHashMap<>();
        ways.put(sender, List.of(sender));
        final Deque<EntryPoint> open = new ArrayDeque<>(List.of(sender));
        final Set<String> circles = new TreeSet<>();
        while (!open.isEmpty()) {
            final EntryPoint reader = open.poll();
            final List<EntryPoint> way = ways.get(reader);
            for (final Handover handover : handovers) {
                if (!handover.reader().equals(reader)) {
                    continue;
                }
                if (way.contains(handover.writer())) {
                    circles.add(describe(handover.writer(), way));
                    continue;
                }
                used.add(handover);
                if (reached.add(handover.writer())) {
                    final List<EntryPoint> longer = new ArrayList<>(way);
                    longer.add(handover.writer());
                    ways.put(handover.writer(), longer);
                    open.add(handover.writer());
                }
            }
        }
        circles.forEach(circle -> findings.add(Finding.of(FindingCategory.HANDOVER_CYCLE, sender.type(), channel,
            circle)));
        final List<EntryPoint> triggers = reached.stream()
            .filter(entry -> handovers.stream().noneMatch(handover -> handover.reader().equals(entry)))
            .sorted(ENTRIES).toList();
        // the writers serialise the messages before they write the tables, the sender passes the text on
        final List<TypeRef> messageTypes = used.stream().map(Handover::writer).distinct()
            .flatMap(writer -> serializedBy.getOrDefault(writer, List.of()).stream()).distinct().toList();
        paths.add(new HandoverPath(channel, sender, used, triggers, messageTypes));
    }

    /**
     * The own types a use case serialises: those of the methods of its participants that its calls reach.
     *
     * @param view     the view of the use case
     * @param adapters the adapter model with the serialisations
     * @return the types, without repetition
     */
    public static List<TypeRef> serializedIn(final UseCaseView view, final AdapterModel adapters) {
        final Set<TypeRef> participants = new LinkedHashSet<>();
        view.participants().forEach(participant -> participants.add(participant.type()));
        final Set<String> called = new LinkedHashSet<>();
        view.steps().forEach(step -> called.add(step.called()));
        return adapters.serializations().stream()
            .filter(found -> participants.contains(found.type())
                && (called.isEmpty() || called.contains(found.method())))
            .flatMap(found -> found.messages().stream()).distinct().toList();
    }

    /**
     * Adds to the channels the application sends to the types serialised along the paths that end at them, so that
     * the channels can be assigned to contract channels by their messages.
     *
     * @param model the model
     * @param paths the paths of handovers
     * @return the model; the same without paths with serialised types
     */
    public static ArchitectureModel withMessageTypes(final ArchitectureModel model, final List<HandoverPath> paths) {
        final Map<String, List<TypeRef>> byChannel = new LinkedHashMap<>();
        paths.stream().filter(path -> !path.messageTypes().isEmpty()).forEach(path -> byChannel
            .computeIfAbsent(path.channel(), ignored -> new ArrayList<>()).addAll(path.messageTypes()));
        if (byChannel.isEmpty()) {
            return model;
        }
        return model.withAdapters(model.adapters().withChannels(channel -> channel.flow() == MessageChannel.Flow.OUT
            && channel.named() && byChannel.containsKey(channel.name())
                ? channel.withMessageTypes(byChannel.get(channel.name())) : channel));
    }

    private static String describe(final EntryPoint closing, final List<EntryPoint> way) {
        final List<String> names = new ArrayList<>();
        for (int i = way.size() - 1; i >= 0; i--) {
            names.add(way.get(i).name());
        }
        names.addFirst(closing.name());
        return String.join(" → ", names);
    }

    private static List<Endpoint> tables(final UseCaseView view) {
        return view.endpoints().stream().filter(endpoint -> endpoint.kind() == EndpointKind.TABLE).toList();
    }

    private static boolean reads(final Endpoint table, final boolean switchedOn) {
        return table.uses().contains(TableUse.READS_ENTRIES)
            && (switchedOn || table.uses().contains(TableUse.CONSUMES));
    }

    private static boolean adds(final Endpoint table, final boolean switchedOn) {
        return table.uses().contains(TableUse.INSERTS) || switchedOn && table.access() == AccessKind.WRITE;
    }

    /**
     * Whether the reader writes on: a further table or a channel.
     */
    private static boolean writesOn(final UseCaseView reader, final String table) {
        return reader.endpoints().stream().anyMatch(endpoint -> endpoint.kind() == EndpointKind.CHANNEL
            || endpoint.kind() == EndpointKind.TABLE && !endpoint.name().equals(table)
                && endpoint.access() == AccessKind.WRITE);
    }

    private static boolean writtenAggregate(final UseCaseView reader, final TypeRef aggregate) {
        return aggregate != null && reader.aggregates().stream()
            .anyMatch(access -> access.aggregate().equals(aggregate) && access.access() == AccessKind.WRITE);
    }
}
