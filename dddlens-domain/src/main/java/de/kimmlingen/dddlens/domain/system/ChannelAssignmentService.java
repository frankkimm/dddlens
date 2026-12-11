package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.api.ContractChannel;
import de.kimmlingen.dddlens.domain.api.ContractMessage;
import de.kimmlingen.dddlens.domain.api.MessageOperation;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Assigns the channels of the code to the channels of the contracts, in this order: the workspace names the contract
 * channel for the name or key of the channel; the types sent or received are messages of exactly one contract
 * channel, or of several of which exactly one has the address; a name or a fixed value of the key is the address of
 * exactly one contract channel, parameters of an address template standing for any part. Where more than one contract channel fits, the operations of the contracts
 * decide, seen from the application whose workspace entry lists the contract; if that leaves several, a single one of
 * the contracts the application lists itself is taken; otherwise the channel is ambiguous. Channels that fit none or several get a finding and the contract channels to choose from.
 */
public final class ChannelAssignmentService {

    /**
     * Assigns the channels of one application.
     *
     * @param application the application
     * @param channels    its channels; channels without name are left out
     * @param contracts   the contracts of the workspace, by the application whose entry lists them
     * @param declared    the contract channel the workspace names for a key or name of the application: the channel
     *                    name or {@code specification#channel}
     * @return assignments, findings and choices
     */
    public Result assign(final String application, final List<MessageChannel> channels,
            final Map<String, List<ApiSpecification>> contracts, final Map<String, String> declared) {
        Objects.requireNonNull(application, "application");
        final List<Candidate> all = candidates(contracts);
        final boolean ownContracts = !contracts.getOrDefault(application, List.of()).isEmpty();
        final List<ChannelAssignment> assignments = new ArrayList<>();
        final List<SystemFinding> findings = new ArrayList<>();
        final List<ChannelChoice> choices = new ArrayList<>();
        for (final List<MessageChannel> group : byName(channels).values()) {
            final MessageChannel first = group.getFirst();
            final String name = first.name();
            final Decision decision = decide(application, group, all, declared.get(name));
            if (decision.chosen() != null) {
                final Candidate chosen = decision.chosen();
                assignments.add(new ChannelAssignment(application, name, chosen.specification().name(),
                    chosen.channel().name(), decision.basis()));
                unmatchedTypes(application, group, chosen).forEach(findings::add);
            } else if (!decision.fitting().isEmpty()) {
                findings.add(SystemFinding.of(SystemFinding.Category.CHANNEL_AMBIGUOUS, application, name,
                    "the channel " + name + " fits the contract channels " + references(decision.fitting(), all)
                        + "; it is assigned to none, the workspace can name one"));
                choices.add(new ChannelChoice(application, name, references(decision.fitting(), all)));
            } else if (decision.declaredMissing() != null) {
                findings.add(SystemFinding.of(SystemFinding.Category.CHANNEL_WITHOUT_CONTRACT, application, name,
                    "the workspace assigns the channel " + name + " to " + decision.declaredMissing()
                        + ", which no contract describes"));
                choices.add(new ChannelChoice(application, name, references(all, all)));
            } else if (ownContracts) {
                findings.add(SystemFinding.of(SystemFinding.Category.CHANNEL_WITHOUT_CONTRACT, application, name,
                    "the channel " + name + " belongs to no channel of the contracts"));
                choices.add(new ChannelChoice(application, name, references(all, all)));
            }
        }
        return new Result(assignments, findings, choices);
    }

    private Decision decide(final String application, final List<MessageChannel> group, final List<Candidate> all,
            final String declaration) {
        if (declaration != null) {
            final ChannelUse use = new ChannelUse(declaration, null);
            final List<Candidate> named = all.stream().filter(candidate -> candidate.channel().name()
                .equals(use.channel()) && (use.specification() == null
                    || candidate.specification().name().equals(use.specification()))).toList();
            final List<Candidate> distinct = distinct(named);
            if (distinct.size() == 1) {
                return new Decision(distinct.getFirst(), ChannelAssignment.Basis.WORKSPACE, List.of(), null);
            }
            if (distinct.isEmpty()) {
                return new Decision(null, null, List.of(), declaration);
            }
            return new Decision(null, null, distinct, null);
        }
        final Set<String> types = new LinkedHashSet<>();
        group.forEach(channel -> channel.messageTypes().forEach(type -> types.add(type.simpleName())));
        final Set<String> names = new LinkedHashSet<>();
        group.forEach(channel -> names.addAll(channel.knownNames()));
        final Predicate<Candidate> byAddress = candidate -> names.stream()
            .anyMatch(name -> candidate.channel().hasAddress(name));
        if (!types.isEmpty()) {
            final Predicate<Candidate> byType = candidate -> types.stream()
                .anyMatch(type -> candidate.channel().carries(type));
            final Decision typed = narrow(application, group, all, byType, ChannelAssignment.Basis.MESSAGE_TYPE);
            if (typed.chosen() != null) {
                return typed;
            }
            if (!typed.fitting().isEmpty()) {
                // Where the types fit several channels, the address decides among them.
                final Decision both = narrow(application, group, all.stream().filter(byType).toList(), byAddress,
                    ChannelAssignment.Basis.ADDRESS);
                return both.chosen() != null ? both : typed;
            }
        }
        return narrow(application, group, all, byAddress, ChannelAssignment.Basis.ADDRESS);
    }

    private Decision narrow(final String application, final List<MessageChannel> group, final List<Candidate> all,
            final Predicate<Candidate> fits, final ChannelAssignment.Basis basis) {
        final List<Candidate> fitting = distinct(all.stream().filter(fits).toList());
        if (fitting.size() == 1) {
            return new Decision(fitting.getFirst(), basis, List.of(), null);
        }
        if (fitting.size() > 1) {
            final List<Candidate> directed = distinct(fitting.stream()
                .filter(candidate -> candidate.directionFits(application, group.getFirst().flow())).toList());
            if (directed.size() == 1) {
                return new Decision(directed.getFirst(), basis, List.of(), null);
            }
            // Of several fitting channels, those of the contracts the application lists itself come first.
            final List<Candidate> own = (directed.isEmpty() ? fitting : directed).stream()
                .filter(candidate -> candidate.owners().contains(application)).toList();
            if (own.size() == 1) {
                return new Decision(own.getFirst(), basis, List.of(), null);
            }
            if (own.size() > 1) {
                return new Decision(null, null, own, null);
            }
        }
        return new Decision(null, null, fitting, null);
    }

    /** Types of the code the assigned contract channel carries no message for. */
    private static List<SystemFinding> unmatchedTypes(final String application, final List<MessageChannel> group,
            final Candidate chosen) {
        final Set<TypeRef> types = new LinkedHashSet<>();
        group.forEach(channel -> types.addAll(channel.messageTypes()));
        final List<SystemFinding> result = new ArrayList<>();
        for (final TypeRef type : types) {
            if (!chosen.channel().carries(type.simpleName())) {
                result.add(SystemFinding.of(SystemFinding.Category.MESSAGE_TYPE_UNMATCHED, application,
                    group.getFirst().name(), "the type " + type.simpleName() + " on channel " + group.getFirst()
                        .name() + " is no message of the contract channel " + chosen.channel().name() + " ("
                        + chosen.channel().messages().stream().map(ContractMessage::name).toList() + ")"));
            }
        }
        return result;
    }

    private static Map<String, List<MessageChannel>> byName(final List<MessageChannel> channels) {
        final Map<String, List<MessageChannel>> result = new LinkedHashMap<>();
        channels.stream().filter(MessageChannel::named).sorted()
            .forEach(channel -> result.computeIfAbsent(channel.name(), key -> new ArrayList<>()).add(channel));
        return result;
    }

    private static List<Candidate> candidates(final Map<String, List<ApiSpecification>> contracts) {
        final List<Candidate> result = new ArrayList<>();
        contracts.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> entry.getValue()
            .forEach(specification -> specification.channels().forEach(channel -> result.add(
                new Candidate(entry.getKey(), specification, channel)))));
        return result;
    }

    /** One candidate per channel of a specification, even if several applications list the specification. */
    private static List<Candidate> distinct(final List<Candidate> candidates) {
        final Map<String, Candidate> result = new LinkedHashMap<>();
        candidates.forEach(candidate -> result.merge(candidate.key(), candidate, Candidate::withOwners));
        return List.copyOf(result.values());
    }

    /**
     * Names contract channels for people: the channel name, or {@code specification#channel} where several
     * specifications have a channel of that name.
     */
    private static List<String> references(final List<Candidate> chosen, final List<Candidate> all) {
        final Set<String> result = new LinkedHashSet<>();
        for (final Candidate candidate : chosen) {
            final long specifications = all.stream().filter(other -> other.channel().name()
                .equals(candidate.channel().name())).map(other -> other.specification().name()).distinct().count();
            result.add(specifications > 1 ? candidate.key() : candidate.channel().name());
        }
        return List.copyOf(result);
    }

    /**
     * What came out of assigning the channels of an application.
     *
     * @param assignments the assignments with their basis
     * @param findings    channels without contract, ambiguous channels, types without message
     * @param choices     the contract channels to choose from for channels without assignment
     */
    public record Result(List<ChannelAssignment> assignments, List<SystemFinding> findings,
            List<ChannelChoice> choices) {

        /**
         * Copies the lists.
         *
         * @param assignments {@code null} becomes empty
         * @param findings    {@code null} becomes empty
         * @param choices     {@code null} becomes empty
         */
        public Result {
            assignments = assignments == null ? List.of() : List.copyOf(assignments);
            findings = findings == null ? List.of() : List.copyOf(findings);
            choices = choices == null ? List.of() : List.copyOf(choices);
        }
    }

    private record Decision(Candidate chosen, ChannelAssignment.Basis basis, List<Candidate> fitting,
            String declaredMissing) {
    }

    /** A channel of a specification, with the applications whose workspace entries list the specification. */
    private record Candidate(Set<String> owners, ApiSpecification specification, ContractChannel channel) {

        Candidate(final String owner, final ApiSpecification specification, final ContractChannel channel) {
            this(Set.of(owner), specification, channel);
        }

        String key() {
            return specification.name() + "#" + channel.name();
        }

        Candidate withOwners(final Candidate other) {
            final Set<String> all = new LinkedHashSet<>(owners);
            all.addAll(other.owners());
            return new Candidate(all, specification, channel);
        }

        /**
         * Whether an operation of the contract on the channel fits the flow: for an application that lists the
         * contract as written, for others turned round; a channel without operations fits both.
         */
        boolean directionFits(final String application, final MessageChannel.Flow flow) {
            final List<MessageOperation> operations = specification.messageOperations().stream()
                .filter(operation -> operation.channel().equals(channel.name())).toList();
            if (operations.isEmpty()) {
                return true;
            }
            MessageOperation.Direction expected = flow == MessageChannel.Flow.OUT ? MessageOperation.Direction.SEND
                : MessageOperation.Direction.RECEIVE;
            if (!owners.contains(application)) {
                expected = expected.reversed();
            }
            final MessageOperation.Direction wanted = expected;
            return operations.stream().anyMatch(operation -> operation.direction() == wanted);
        }
    }
}
