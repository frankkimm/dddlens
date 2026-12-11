package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.api.ContractChannel;
import de.kimmlingen.dddlens.domain.api.ContractMessage;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ApplicationParticipant;
import de.kimmlingen.dddlens.domain.usecase.HandoverDerivation;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * What the drawing of a channel of the contracts shows, the same in every output: the participants sending to it,
 * each with the adapter that sends and how it hands messages on; the channel with its address and messages; the
 * participants receiving from it, each with the adapter that receives and the queues or subscriptions it reads
 * through; and before the senders the use cases that start the paths of handovers over tables.
 *
 * @param specification the description the channel belongs to
 * @param channel       the name of the channel
 * @param title         its title, else its name
 * @param address       its address or template; {@code null} if none
 * @param messages      the names of its messages
 * @param senders       the sending ends, ordered by participant and adapter
 * @param receivers     the receiving ends, ordered by participant and adapter
 * @param steps         the lines of the paths of handovers from the triggers to the senders, without repetition
 */
public record ContractChannelDrawing(String specification, String channel, String title, String address,
        List<String> messages, List<End> senders, List<End> receivers, List<Step> steps) {

    /**
     * Validates and copies.
     *
     * @param specification not {@code null}
     * @param channel       not {@code null}
     * @param title         {@code null} or blank becomes the name of the channel
     * @param address       address or {@code null}
     * @param messages      {@code null} becomes empty
     * @param senders       {@code null} becomes empty
     * @param receivers     {@code null} becomes empty
     * @param steps         {@code null} becomes empty
     */
    public ContractChannelDrawing {
        Objects.requireNonNull(specification, "specification");
        Objects.requireNonNull(channel, "channel");
        title = title == null || title.isBlank() ? channel : title;
        messages = messages == null ? List.of() : List.copyOf(messages);
        senders = senders == null ? List.of() : List.copyOf(senders);
        receivers = receivers == null ? List.of() : List.copyOf(receivers);
        steps = steps == null ? List.of() : List.copyOf(steps);
    }

    /**
     * Returns the key of the channel.
     *
     * @return {@code specification#channel}
     */
    public String key() {
        return specification + "#" + channel;
    }

    /**
     * One end of the channel: a participant that sends to it or receives from it.
     *
     * @param participant the application or external system
     * @param external    {@code true} for a system without code in the workspace
     * @param adapter     qualified name of the adapter that sends or receives; {@code null} if unknown
     * @param details     for a sender how it hands messages on per profile, e.g. {@code prod: point-to-point}; for a
     *                    receiver the queues or subscriptions it reads through
     */
    public record End(String participant, boolean external, String adapter, List<String> details) {

        /**
         * Validates and copies.
         *
         * @param participant not {@code null}
         * @param external    whether the participant is external
         * @param adapter     adapter or {@code null}
         * @param details     {@code null} becomes empty
         */
        public End {
            Objects.requireNonNull(participant, "participant");
            details = details == null ? List.of() : List.copyOf(details);
        }
    }

    /**
     * One line of a path of handovers: from a use case over a table to the use case reading it, or from the sending
     * use case to the participant that sends.
     *
     * @param application the application the use cases belong to
     * @param from        qualified name of the writing or sending use case
     * @param table       the table; {@code null} from the sending use case to its participant
     * @param to          qualified name of the reading use case, or the name of the sending participant
     */
    public record Step(String application, String from, String table, String to) {

        /**
         * Validates.
         *
         * @param application not {@code null}
         * @param from        not {@code null}
         * @param table       table or {@code null}
         * @param to          not {@code null}
         */
        public Step {
            Objects.requireNonNull(application, "application");
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(to, "to");
        }

        /**
         * Tells whether the line leads to the sending participant.
         *
         * @return {@code true} without a table
         */
        public boolean toParticipant() {
            return table == null;
        }
    }

    /**
     * Returns one drawing per channel of the contracts of a system, in the order of the descriptions and their
     * channels.
     *
     * @param system the system
     * @return the drawings; empty without contracts
     */
    public static List<ContractChannelDrawing> of(final SystemModel system) {
        final List<ContractChannelDrawing> result = new ArrayList<>();
        for (final ApiSpecification specification : system.contracts().distinct()) {
            for (final ContractChannel channel : specification.channels()) {
                result.add(of(system, specification.name(), channel));
            }
        }
        return List.copyOf(result);
    }

    private static ContractChannelDrawing of(final SystemModel system, final String specification,
            final ContractChannel channel) {
        final String key = specification + "#" + channel.name();
        final Map<List<String>, Set<String>> senders = new TreeMap<>(ContractChannelDrawing::compare);
        final Map<List<String>, Set<String>> receivers = new TreeMap<>(ContractChannelDrawing::compare);
        final Set<Step> steps = new LinkedHashSet<>();
        for (final ChannelAssignment assignment : system.contracts().assignments()) {
            if (!assignment.specification().equals(specification)
                || !assignment.contractChannel().equals(channel.name())) {
                continue;
            }
            final List<ApplicationParticipant> applications = applications(system, assignment.application());
            applications.stream().flatMap(application -> application.handoverPaths().stream())
                .filter(path -> path.channel().equals(assignment.channel()))
                .forEach(path -> steps.addAll(steps(path, assignment.application())));
            applications.stream().flatMap(application -> application.channels().stream())
                .filter(code -> code.named() && code.name().equals(assignment.channel())).forEach(code -> {
                    final List<String> end = List.of(assignment.application(),
                        code.type() == null ? "" : code.type().qualifiedName());
                    if (code.flow() == MessageChannel.Flow.OUT) {
                        final Set<String> kinds = senders.computeIfAbsent(end, ignored -> new TreeSet<>());
                        if (code.destination() != null) {
                            code.destination().distribution().forEach((profile, kind) -> kinds.add((profile.isEmpty()
                                ? "" : profile + ": ") + kind.name().toLowerCase(Locale.ROOT).replace('_', '-')));
                        }
                    } else {
                        receivers.computeIfAbsent(end, ignored -> new TreeSet<>()).addAll(code.subscriptions());
                    }
                });
        }
        // external systems take part through the relations the workspace declares for them
        for (final ChannelRelation relation : system.channelRelations()) {
            if (key.equals(relation.contractChannel())) {
                if (!known(senders, relation.from())) {
                    senders.computeIfAbsent(List.of(relation.from(), ""), ignored -> new TreeSet<>());
                }
                final Set<String> queues = known(receivers, relation.to())
                    ? receivers.entrySet().stream().filter(entry -> entry.getKey().get(0).equals(relation.to()))
                        .findFirst().orElseThrow().getValue()
                    : receivers.computeIfAbsent(List.of(relation.to(), ""), ignored -> new TreeSet<>());
                if (relation.subscription() != null) {
                    queues.add(relation.subscription());
                }
            }
        }
        return new ContractChannelDrawing(specification, channel.name(), channel.title(),
            channel.address() == null ? null : channel.address().text(),
            channel.messages().stream().map(ContractMessage::name).toList(), ends(system, senders),
            ends(system, receivers), List.copyOf(steps));
    }

    /** The applications of the system with a name. */
    private static List<ApplicationParticipant> applications(final SystemModel system, final String name) {
        return system.participants().stream().filter(ApplicationParticipant.class::isInstance)
            .map(ApplicationParticipant.class::cast).filter(application -> application.name().equals(name)).toList();
    }

    /** The lines of a path of handovers from its triggers to the sending participant. */
    private static List<Step> steps(final HandoverDerivation.HandoverPath path, final String participant) {
        final List<Step> lines = new ArrayList<>();
        for (int index = path.handovers().size() - 1; index >= 0; index--) {
            final HandoverDerivation.Handover handover = path.handovers().get(index);
            lines.add(new Step(participant, handover.writer().type().qualifiedName(), handover.table(),
                handover.reader().type().qualifiedName()));
        }
        lines.add(new Step(participant, path.sender().type().qualifiedName(), null, participant));
        return lines;
    }

    private static boolean known(final Map<List<String>, Set<String>> ends, final String participant) {
        return ends.keySet().stream().anyMatch(end -> end.get(0).equals(participant));
    }

    private static List<End> ends(final SystemModel system, final Map<List<String>, Set<String>> ends) {
        return ends.entrySet().stream().map(entry -> new End(entry.getKey().get(0),
            applications(system, entry.getKey().get(0)).isEmpty(),
            entry.getKey().get(1).isEmpty() ? null : entry.getKey().get(1), List.copyOf(entry.getValue()))).toList();
    }

    private static int compare(final List<String> left, final List<String> right) {
        final int participant = left.get(0).compareTo(right.get(0));
        return participant != 0 ? participant : left.get(1).compareTo(right.get(1));
    }
}
