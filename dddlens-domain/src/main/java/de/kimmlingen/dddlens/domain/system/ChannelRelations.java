package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.adapter.Destination.Distribution;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.NameSource;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.system.SystemFinding.Category;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiPredicate;

/**
 * Connects senders and receivers of channels across the system. A channel assigned to a contract channel meets every
 * other end of that contract channel, external systems included through what the workspace declares; a channel
 * without contract meets the channels of the same technology known under one of its names. Each relation tells what
 * it rests on and, at the receiver, the queue or subscription it reads through.
 * <p>
 * Over contract channels it also reports senders nobody receives from, receivers whose way of reading does not fit
 * the distribution of the sender, and several receivers sharing an address that hands each message to one of them.
 */
public final class ChannelRelations {

    /** Start of the key of a channel known by its name in the code rather than by a contract channel. */
    private static final String CODE = "code\n";

    /**
     * Result of connecting the channels.
     *
     * @param relations the relations, sorted
     * @param findings  what does not fit
     */
    public record Result(List<ChannelRelation> relations, List<SystemFinding> findings) {

        /**
         * Copies the lists.
         *
         * @param relations {@code null} becomes empty
         * @param findings  {@code null} becomes empty
         */
        public Result {
            relations = relations == null ? List.of() : relations.stream().sorted().toList();
            findings = findings == null ? List.of() : List.copyOf(findings);
        }
    }

    /** One end of a connection: who, through which channel name, with which subscription and on what basis. */
    private record End(String participant, String channel, Set<String> subscriptions,
            Map<String, Distribution> distribution, ChannelRelation.Basis basis, boolean external) {
    }

    /**
     * Connects the channels.
     *
     * @param channels  the channels of the analysed applications, by application
     * @param contracts the contracts with the assignment of the channels
     * @param externals the external systems of the workspace with the contract channels they send to and receive from
     * @param declared  whether the workspace declares a relationship between two participants; such pairs are not
     *                  connected again by name, only over contract channels
     * @return relations and findings
     */
    public Result connect(final Map<String, List<MessageChannel>> channels, final SystemContracts contracts,
            final List<ExternalSystem> externals, final BiPredicate<String, String> declared) {
        Objects.requireNonNull(channels, "channels");
        final SystemContracts known = contracts == null ? SystemContracts.NONE : contracts;
        final Map<String, List<End>> senders = new TreeMap<>();
        final Map<String, List<End>> receivers = new TreeMap<>();
        final Set<String> contractKeys = new TreeSet<>();
        // the applications in the order of their names, so that findings come out the same in every run
        new TreeMap<>(channels).forEach((application, list) -> {
            for (final MessageChannel channel : list) {
                if (!channel.named()) {
                    continue;
                }
                final Map<String, List<End>> side = channel.flow() == MessageChannel.Flow.OUT ? senders : receivers;
                final Optional<ChannelAssignment> assignment = known.assignment(application, channel.name());
                final Map<String, Distribution> distribution = channel.destination() == null ? Map.of()
                    : channel.destination().distribution();
                if (assignment.isPresent()) {
                    final String key = contractKey(assignment.get().specification(),
                        assignment.get().contractChannel());
                    contractKeys.add(key);
                    side.computeIfAbsent(key, ignored -> new ArrayList<>()).add(new End(application, channel.name(),
                        channel.subscriptions(), distribution, assignment.get().basis()
                            == ChannelAssignment.Basis.WORKSPACE ? ChannelRelation.Basis.WORKSPACE
                                : ChannelRelation.Basis.CONTRACT, false));
                    continue;
                }
                final ChannelRelation.Basis basis = channel.source() == NameSource.CONFIGURATION
                    ? ChannelRelation.Basis.CONFIGURATION : ChannelRelation.Basis.CODE_NAME;
                for (final String name : channel.knownNames()) {
                    side.computeIfAbsent(codeKey(channel.technology(), name), ignored -> new ArrayList<>())
                        .add(new End(application, channel.name(), channel.subscriptions(), distribution, basis,
                            false));
                }
            }
        });
        for (final ExternalSystem external : externals == null ? List.<ExternalSystem>of() : externals) {
            external.sends().forEach(use -> resolve(known, use).ifPresent(key -> {
                contractKeys.add(key);
                senders.computeIfAbsent(key, ignored -> new ArrayList<>()).add(new End(external.name(), use.channel(),
                    Set.of(), Map.of(), ChannelRelation.Basis.WORKSPACE, true));
            }));
            external.receives().forEach(use -> resolve(known, use).ifPresent(key -> {
                contractKeys.add(key);
                receivers.computeIfAbsent(key, ignored -> new ArrayList<>()).add(new End(external.name(),
                    use.channel(), use.subscription() == null ? Set.of() : Set.of(use.subscription()), Map.of(),
                    ChannelRelation.Basis.WORKSPACE, true));
            }));
        }
        final Set<ChannelRelation> relations = new TreeSet<>();
        final Set<String> connected = new java.util.HashSet<>();
        final List<SystemFinding> findings = new ArrayList<>();
        senders.forEach((key, from) -> {
            final boolean contract = contractKeys.contains(key);
            final List<End> to = receivers.getOrDefault(key, List.of());
            for (final End sender : from) {
                for (final End receiver : to) {
                    // a relationship the workspace declares replaces a connection by name only, not one over a
                    // contract channel: that one is a channel of its own beside the declared interface
                    if (sender.participant().equals(receiver.participant())
                        || !contract && declared.test(sender.participant(), receiver.participant())) {
                        continue;
                    }
                    final List<String> subscriptions = receiver.subscriptions().isEmpty() ? java.util.Collections
                        .singletonList(null) : List.copyOf(receiver.subscriptions());
                    final MessageChannel.Technology technology = technology(key, channels, sender);
                    // a channel known under several names connects a pair once
                    if (!contract && !connected.add(sender.participant() + "\n" + receiver.participant() + "\n"
                        + technology + "\n" + sender.channel() + "\n" + receiver.channel())) {
                        continue;
                    }
                    for (final String subscription : subscriptions) {
                        relations.add(new ChannelRelation(sender.participant(), receiver.participant(),
                            shownName(key, contract), technology, contract ? key : null, subscription,
                            weaker(sender.basis(), receiver.basis())));
                    }
                }
            }
            if (contract) {
                check(key, from, to, findings);
            }
        });
        return new Result(new ArrayList<>(relations), findings);
    }

    /**
     * Reports, for one contract channel, senders without receiver, incompatible ways of reading and shared
     * point-to-point addresses; each pair or address once.
     */
    private static void check(final String key, final List<End> senders, final List<End> receivers,
            final List<SystemFinding> findings) {
        if (receivers.isEmpty()) {
            final Set<String> named = new TreeSet<>();
            senders.forEach(sender -> named.add(sender.participant()));
            named.forEach(sender -> findings.add(SystemFinding.of(Category.CHANNEL_WITHOUT_RECEIVER, sender, key,
                sender + " sends to the contract channel " + key + ", but no application and no external system"
                    + " receives from it")));
            return;
        }
        final Set<String> reported = new TreeSet<>();
        for (final End sender : senders) {
            for (final End receiver : receivers) {
                if (sender.participant().equals(receiver.participant())) {
                    continue;
                }
                final boolean subscribed = !receiver.subscriptions().isEmpty();
                final List<String> profiles = new ArrayList<>();
                sender.distribution().forEach((profile, distribution) -> {
                    if (distribution == Distribution.POINT_TO_POINT && subscribed
                        || distribution == Distribution.PUBLISH_SUBSCRIBE && !subscribed) {
                        profiles.add(profile.equals(ConfigurationValue.DEFAULT_PROFILE) ? "default" : profile);
                    }
                });
                if (!profiles.isEmpty() && reported.add(sender.participant() + "\n" + receiver.participant())) {
                    findings.add(SystemFinding.of(Category.DISTRIBUTION_INCOMPATIBLE, sender.participant(),
                        key + " → " + receiver.participant(), sender.participant() + " hands each message on "
                            + "the contract channel " + key + (subscribed
                                ? " to one receiver, but " + receiver.participant() + " reads it through the"
                                    + " subscription " + String.join(", ", receiver.subscriptions())
                                : " to every subscription, but " + receiver.participant() + " reads the address"
                                    + " itself") + " (profiles: " + String.join(", ", profiles) + ")"));
                }
            }
        }
        final boolean pointToPoint = senders.stream().anyMatch(sender -> sender.distribution().containsValue(
            Distribution.POINT_TO_POINT));
        final Set<String> sharing = new TreeSet<>();
        receivers.stream().filter(receiver -> receiver.subscriptions().isEmpty())
            .forEach(receiver -> sharing.add(receiver.participant()));
        if (pointToPoint && sharing.size() > 1) {
            findings.add(SystemFinding.of(Category.SHARED_POINT_TO_POINT, sharing.iterator().next(), key,
                String.join(", ", sharing) + " read the contract channel " + key + " at the same address, which"
                    + " hands each message to only one of them"));
        }
    }

    /** The key of a contract channel an external system uses, if a contract has that channel. */
    private static Optional<String> resolve(final SystemContracts contracts, final ChannelUse use) {
        for (final ApiSpecification specification : contracts.distinct()) {
            if (use.specification() != null && !use.specification().equals(specification.name())) {
                continue;
            }
            if (specification.channels().stream().anyMatch(channel -> channel.name().equals(use.channel()))) {
                return Optional.of(contractKey(specification.name(), use.channel()));
            }
        }
        return Optional.empty();
    }

    private static MessageChannel.Technology technology(final String key, final Map<String,
            List<MessageChannel>> channels, final End sender) {
        if (key.startsWith(CODE)) {
            return MessageChannel.Technology.valueOf(key.substring(CODE.length(), key.indexOf('\n',
                CODE.length())));
        }
        return channels.getOrDefault(sender.participant(), List.of()).stream()
            .filter(channel -> sender.channel().equals(channel.name())).map(MessageChannel::technology)
            .findFirst().orElse(MessageChannel.Technology.UNKNOWN);
    }

    /** The weaker of two bases, so that a relation names what it most depends on. */
    private static ChannelRelation.Basis weaker(final ChannelRelation.Basis first,
            final ChannelRelation.Basis second) {
        final List<ChannelRelation.Basis> order = List.of(ChannelRelation.Basis.WORKSPACE,
            ChannelRelation.Basis.CONTRACT, ChannelRelation.Basis.CONFIGURATION, ChannelRelation.Basis.CODE_NAME);
        return order.indexOf(first) <= order.indexOf(second) ? first : second;
    }

    private static String codeKey(final MessageChannel.Technology technology, final String name) {
        return CODE + technology.name() + "\n" + name;
    }

    private static String contractKey(final String specification, final String channel) {
        return specification + "#" + channel;
    }

    /** The name a relation shows: the contract channel, or the name both ends share in their code. */
    private static String shownName(final String key, final boolean contract) {
        return contract ? key.substring(key.lastIndexOf('#') + 1) : key.substring(key.lastIndexOf('\n') + 1);
    }
}
