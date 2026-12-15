package de.kimmlingen.dddlens.domain.export;

import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.system.ApiContract;
import de.kimmlingen.dddlens.domain.system.ContractChannelDrawing;
import de.kimmlingen.dddlens.domain.system.ProcessLink;
import de.kimmlingen.dddlens.domain.system.SystemGroups;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Content of the export of a system overview ({@code system.json}) as read back.
 *
 * @param label              name of the state for messages and reports
 * @param formatVersion      version of the format
 * @param participants       applications and external systems, sorted by name
 * @param interfaceRelations connections between participants, sorted
 * @param contextRelations   relationships of the context map, sorted
 * @param conceptLinks       conceptual dependencies between systems, sorted
 * @param frontends          the frontends read in the run, with their match
 * @param channels           the named message channels of the applications with their contract channel, sorted
 * @param contractChannels   the channels of the contracts as {@code specification#channel}, sorted
 * @param contractDetails    the channels of the contracts with title, address, messages and operations
 * @param channelLinks       the connections over channels, sorted
 * @param findings           the findings of the system overview
 * @param processLinks       the process map: the processes of the applications with what they reach, sorted
 * @param deployment         the deliveries and the catalogue; {@link ExportedDeployment#NONE} without
 * @param apiContracts       the specifications of HTTP operations as contracts, sorted
 * @param groups             the systems the applications, frontends and external systems belong to
 */
public record ExportedSystem(String label, int formatVersion, List<Participant> participants,
        List<InterfaceLink> interfaceRelations, List<ContextLink> contextRelations, List<ConceptLink> conceptLinks,
        List<AnalysedFrontend> frontends, List<Channel> channels, List<String> contractChannels,
        List<ContractChannelDetail> contractDetails, List<ChannelLink> channelLinks, List<Finding> findings,
        List<ProcessLink> processLinks, ExportedDeployment deployment, List<ApiContract> apiContracts,
        SystemGroups groups) {

    /**
     * Validates and normalises the components.
     *
     * @param label              not blank
     * @param formatVersion      at least {@code 1}
     * @param participants       participants; {@code null} becomes empty
     * @param interfaceRelations connections; {@code null} becomes empty
     * @param contextRelations   relationships; {@code null} becomes empty
     * @param conceptLinks       conceptual dependencies; {@code null} becomes empty
     * @param frontends          {@code null} becomes empty
     * @param channels           {@code null} becomes empty
     * @param contractChannels   {@code null} becomes empty
     * @param contractDetails    {@code null} becomes empty
     * @param channelLinks       {@code null} becomes empty
     * @param findings           {@code null} becomes empty
     * @param processLinks       {@code null} becomes empty
     * @param deployment         {@code null} becomes {@link ExportedDeployment#NONE}
     * @param apiContracts       {@code null} becomes empty
     * @param groups             {@code null} becomes none
     */
    public ExportedSystem {
        groups = groups == null ? SystemGroups.NONE : groups;
        apiContracts = apiContracts == null ? List.of() : apiContracts.stream().sorted().toList();
        deployment = deployment == null ? ExportedDeployment.NONE : deployment;
        processLinks = processLinks == null ? List.of() : processLinks.stream().sorted().toList();
        contractDetails = contractDetails == null ? List.of() : List.copyOf(contractDetails);
        channelLinks = channelLinks == null ? List.of() : channelLinks.stream().sorted().toList();
        findings = findings == null ? List.of() : List.copyOf(findings);
        channels = channels == null ? List.of() : channels.stream().sorted().toList();
        contractChannels = contractChannels == null ? List.of() : contractChannels.stream().sorted().toList();
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("label must not be blank");
        }
        if (formatVersion < 1) {
            throw new IllegalArgumentException("formatVersion must be at least 1: " + formatVersion);
        }
        participants = participants == null ? List.of()
            : participants.stream().sorted(Comparator.comparing(Participant::name)).toList();
        interfaceRelations = interfaceRelations == null ? List.of() : interfaceRelations.stream().sorted().toList();
        contextRelations = contextRelations == null ? List.of() : contextRelations.stream().sorted().toList();
        conceptLinks = conceptLinks == null ? List.of() : conceptLinks.stream().sorted().toList();
        frontends = frontends == null ? List.of() : List.copyOf(frontends);
    }

    /**
     * Creates an export whose boxes belong to no system.
     *
     * @param label              name for reports
     * @param formatVersion      version of the format
     * @param participants       the participants
     * @param interfaceRelations the connections over interfaces
     * @param contextRelations   the relationships of the context map
     * @param conceptLinks       the conceptual dependencies
     * @param frontends          the frontends
     * @param channels           the named message channels
     * @param contractChannels   the channels of the contracts
     * @param contractDetails    the channels of the contracts in detail
     * @param channelLinks       the connections over channels
     * @param findings           the findings
     * @param processLinks       the process map
     * @param deployment         the deliveries and the catalogue
     * @param apiContracts       the contracts of HTTP operations
     */
    public ExportedSystem(final String label, final int formatVersion, final List<Participant> participants,
            final List<InterfaceLink> interfaceRelations, final List<ContextLink> contextRelations,
            final List<ConceptLink> conceptLinks, final List<AnalysedFrontend> frontends,
            final List<Channel> channels, final List<String> contractChannels,
            final List<ContractChannelDetail> contractDetails, final List<ChannelLink> channelLinks,
            final List<Finding> findings, final List<ProcessLink> processLinks, final ExportedDeployment deployment,
            final List<ApiContract> apiContracts) {
        this(label, formatVersion, participants, interfaceRelations, contextRelations, conceptLinks, frontends,
            channels, contractChannels, contractDetails, channelLinks, findings, processLinks, deployment,
            apiContracts, null);
    }

    /**
     * Creates an export without contracts of HTTP operations.
     *
     * @param label              name for reports
     * @param formatVersion      version of the format
     * @param participants       the participants
     * @param interfaceRelations the connections over interfaces
     * @param contextRelations   the relationships of the context map
     * @param conceptLinks       the conceptual dependencies
     * @param frontends          the frontends
     * @param channels           the named message channels
     * @param contractChannels   the channels of the contracts
     * @param contractDetails    the channels of the contracts in detail
     * @param channelLinks       the connections over channels
     * @param findings           the findings
     * @param processLinks       the process map
     * @param deployment         the deliveries and the catalogue
     */
    public ExportedSystem(final String label, final int formatVersion, final List<Participant> participants,
            final List<InterfaceLink> interfaceRelations, final List<ContextLink> contextRelations,
            final List<ConceptLink> conceptLinks, final List<AnalysedFrontend> frontends,
            final List<Channel> channels, final List<String> contractChannels,
            final List<ContractChannelDetail> contractDetails, final List<ChannelLink> channelLinks,
            final List<Finding> findings, final List<ProcessLink> processLinks, final ExportedDeployment deployment) {
        this(label, formatVersion, participants, interfaceRelations, contextRelations, conceptLinks, frontends,
            channels, contractChannels, contractDetails, channelLinks, findings, processLinks, deployment, null);
    }

    /**
     * Creates an export without process map, deliveries and catalogue.
     *
     * @param label              name for reports
     * @param formatVersion      version of the format
     * @param participants       the participants
     * @param interfaceRelations the connections over interfaces
     * @param contextRelations   the relationships of the context map
     * @param conceptLinks       the conceptual dependencies
     * @param frontends          the frontends
     * @param channels           the named message channels
     * @param contractChannels   the channels of the contracts
     * @param contractDetails    the channels of the contracts in detail
     * @param channelLinks       the connections over channels
     * @param findings           the findings
     */
    public ExportedSystem(final String label, final int formatVersion, final List<Participant> participants,
            final List<InterfaceLink> interfaceRelations, final List<ContextLink> contextRelations,
            final List<ConceptLink> conceptLinks, final List<AnalysedFrontend> frontends,
            final List<Channel> channels, final List<String> contractChannels,
            final List<ContractChannelDetail> contractDetails, final List<ChannelLink> channelLinks,
            final List<Finding> findings) {
        this(label, formatVersion, participants, interfaceRelations, contextRelations, conceptLinks, frontends,
            channels, contractChannels, contractDetails, channelLinks, findings, null, null);
    }

    /**
     * Creates an export without channels.
     *
     * @param label              name for reports
     * @param formatVersion      version of the format
     * @param participants       the participants
     * @param interfaceRelations the connections over interfaces
     * @param contextRelations   the relationships of the context map
     * @param conceptLinks       the conceptual dependencies
     * @param frontends          the frontends
     */
    public ExportedSystem(final String label, final int formatVersion, final List<Participant> participants,
            final List<InterfaceLink> interfaceRelations, final List<ContextLink> contextRelations,
            final List<ConceptLink> conceptLinks, final List<AnalysedFrontend> frontends) {
        this(label, formatVersion, participants, interfaceRelations, contextRelations, conceptLinks, frontends, null,
            null);
    }

    /**
     * Creates an export without details of the contract channels, channel connections and findings.
     *
     * @param label              name for reports
     * @param formatVersion      version of the format
     * @param participants       the participants
     * @param interfaceRelations the connections over interfaces
     * @param contextRelations   the relationships of the context map
     * @param conceptLinks       the conceptual dependencies
     * @param frontends          the frontends
     * @param channels           the named channels
     * @param contractChannels   the contract channels
     */
    public ExportedSystem(final String label, final int formatVersion, final List<Participant> participants,
            final List<InterfaceLink> interfaceRelations, final List<ContextLink> contextRelations,
            final List<ConceptLink> conceptLinks, final List<AnalysedFrontend> frontends,
            final List<Channel> channels, final List<String> contractChannels) {
        this(label, formatVersion, participants, interfaceRelations, contextRelations, conceptLinks, frontends,
            channels, contractChannels, null, null, null);
    }

    /**
     * Returns a contract channel with its details.
     *
     * @param key {@code specification#channel}
     * @return the details, if the export has the channel
     */
    public java.util.Optional<ContractChannelDetail> contractChannel(final String key) {
        return contractDetails.stream().filter(detail -> detail.key().equals(key)).findFirst();
    }

    /**
     * A channel of a contract as exported.
     *
     * @param specification the description it belongs to
     * @param name          its name
     * @param title         its title; {@code null} if none
     * @param description   its description; {@code null} if none
     * @param address       its address or template; {@code null} if none
     * @param messages      its messages, each with the schema of its payload in parentheses where it differs
     * @param operations    the operations on it, e.g. {@code publish: send}
     * @param drawing       what its drawing shows; {@code null} in exports written before it was added
     */
    public record ContractChannelDetail(String specification, String name, String title, String description,
            String address, List<String> messages, List<String> operations, ContractChannelDrawing drawing) {

        /**
         * Validates and copies.
         *
         * @param specification not {@code null}
         * @param name          not {@code null}
         * @param title         title or {@code null}
         * @param description   description or {@code null}
         * @param address       address or {@code null}
         * @param messages      {@code null} becomes empty
         * @param operations    {@code null} becomes empty
         * @param drawing       drawing or {@code null}
         */
        public ContractChannelDetail {
            Objects.requireNonNull(specification, "specification");
            Objects.requireNonNull(name, "name");
            messages = messages == null ? List.of() : List.copyOf(messages);
            operations = operations == null ? List.of() : List.copyOf(operations);
        }

        /**
         * Creates the details without a drawing.
         *
         * @param specification not {@code null}
         * @param name          not {@code null}
         * @param title         title or {@code null}
         * @param description   description or {@code null}
         * @param address       address or {@code null}
         * @param messages      {@code null} becomes empty
         * @param operations    {@code null} becomes empty
         */
        public ContractChannelDetail(final String specification, final String name, final String title,
                final String description, final String address, final List<String> messages,
                final List<String> operations) {
            this(specification, name, title, description, address, messages, operations, null);
        }

        /**
         * Returns the key of the channel.
         *
         * @return {@code specification#channel}
         */
        public String key() {
            return specification + "#" + name;
        }
    }

    /**
     * A connection over a channel as exported.
     *
     * @param from            sending participant
     * @param to              receiving participant
     * @param channel         the channel, or the contract channel
     * @param technology      label of the technology
     * @param contractChannel {@code specification#channel}; {@code null} without contract
     * @param subscription    queue or subscription of the receiver; {@code null} if it reads the address
     * @param basis           what the connection rests on, e.g. {@code contract}
     */
    public record ChannelLink(String from, String to, String channel, String technology, String contractChannel,
            String subscription, String basis) implements Comparable<ChannelLink> {

        /**
         * Validates.
         *
         * @param from            not {@code null}
         * @param to              not {@code null}
         * @param channel         not {@code null}
         * @param technology      technology
         * @param contractChannel contract channel or {@code null}
         * @param subscription    subscription or {@code null}
         * @param basis           basis
         */
        public ChannelLink {
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(to, "to");
            Objects.requireNonNull(channel, "channel");
        }

        /** {@inheritDoc}. */
        @Override
        public int compareTo(final ChannelLink other) {
            return Comparator.comparing(ChannelLink::channel).thenComparing(ChannelLink::from)
                .thenComparing(ChannelLink::to)
                .thenComparing(link -> String.valueOf(link.subscription())).compare(this, other);
        }
    }

    /**
     * A finding of the system overview as exported.
     *
     * @param severity    e.g. {@code warning}
     * @param category    e.g. {@code channel-without-receiver}
     * @param participant the participant it concerns
     * @param subject     what it concerns
     * @param message     the message
     */
    public record Finding(String severity, String category, String participant, String subject, String message) {
    }

    /**
     * Returns the channels of an application.
     *
     * @param application the application
     * @return its named channels
     */
    public List<Channel> channels(final String application) {
        return channels.stream().filter(channel -> channel.application().equals(application)).toList();
    }

    /**
     * A named message channel of an application as exported, with its contract channel or the contract channels to
     * choose from.
     *
     * @param application     the application
     * @param name            name or configuration key of the channel
     * @param technology      label of the technology
     * @param direction       {@code in} or {@code out}
     * @param adapter         qualified name of the sending or receiving class
     * @param configKey       configuration key; {@code null} if the name stands in the code
     * @param values          values of the key per profile; empty without key
     * @param messageTypes    qualified names of the types sent or received
     * @param specification   description of the contract channel; {@code null} without assignment
     * @param contractChannel the assigned contract channel; {@code null} without assignment
     * @param basis           what the assignment rests on; {@code null} without assignment
     * @param candidates      the contract channels to choose from; empty with assignment or without contracts
     * @param distribution    how a sender hands messages on, per profile, e.g. {@code prod: publish-subscribe}
     * @param subscriptions   the queues or subscriptions a receiver reads through
     */
    public record Channel(String application, String name, String technology, String direction, String adapter,
            String configKey, java.util.Map<String, String> values, List<String> messageTypes, String specification,
            String contractChannel, String basis, List<String> candidates, List<String> distribution,
            List<String> subscriptions) implements Comparable<Channel> {

        /**
         * Creates a channel without distribution and subscriptions.
         *
         * @param application     see the components
         * @param name            see the components
         * @param technology      see the components
         * @param direction       see the components
         * @param adapter         see the components
         * @param configKey       see the components
         * @param values          see the components
         * @param messageTypes    see the components
         * @param specification   see the components
         * @param contractChannel see the components
         * @param basis           see the components
         * @param candidates      see the components
         */
        public Channel(final String application, final String name, final String technology,
                final String direction, final String adapter, final String configKey,
                final java.util.Map<String, String> values, final List<String> messageTypes,
                final String specification, final String contractChannel, final String basis,
                final List<String> candidates) {
            this(application, name, technology, direction, adapter, configKey, values, messageTypes, specification,
                contractChannel, basis, candidates, null, null);
        }

        /**
         * Validates and copies.
         *
         * @param application     not {@code null}
         * @param name            not {@code null}
         * @param technology      technology
         * @param direction       direction
         * @param adapter         adapter
         * @param configKey       key or {@code null}
         * @param values          {@code null} becomes empty
         * @param messageTypes    {@code null} becomes empty
         * @param specification   description or {@code null}
         * @param contractChannel contract channel or {@code null}
         * @param basis           basis or {@code null}
         * @param candidates      {@code null} becomes empty
         * @param distribution    {@code null} becomes empty
         * @param subscriptions   {@code null} becomes empty
         */
        public Channel {
            Objects.requireNonNull(application, "application");
            Objects.requireNonNull(name, "name");
            values = values == null ? java.util.Map.of() : java.util.Collections.unmodifiableMap(
                new java.util.LinkedHashMap<>(values));
            messageTypes = messageTypes == null ? List.of() : List.copyOf(messageTypes);
            candidates = candidates == null ? List.of() : List.copyOf(candidates);
            distribution = distribution == null ? List.of() : List.copyOf(distribution);
            subscriptions = subscriptions == null ? List.of() : List.copyOf(subscriptions);
        }

        /** {@inheritDoc}. */
        @Override
        public int compareTo(final Channel other) {
            return Comparator.comparing(Channel::application).thenComparing(Channel::name)
                .thenComparing(channel -> String.valueOf(channel.direction()))
                .thenComparing(channel -> String.valueOf(channel.adapter())).compare(this, other);
        }
    }

    /**
     * Creates an export without frontends.
     *
     * @param label              name for reports
     * @param formatVersion      version of the format
     * @param participants       the participants
     * @param interfaceRelations the connections over interfaces
     * @param contextRelations   the relationships of the context map
     * @param conceptLinks       the conceptual dependencies
     */
    public ExportedSystem(final String label, final int formatVersion, final List<Participant> participants,
            final List<InterfaceLink> interfaceRelations, final List<ContextLink> contextRelations,
            final List<ConceptLink> conceptLinks) {
        this(label, formatVersion, participants, interfaceRelations, contextRelations, conceptLinks, null);
    }

    /**
     * Creates an export without conceptual dependencies.
     *
     * @param label              label
     * @param formatVersion      format version
     * @param participants       participants
     * @param interfaceRelations connections
     * @param contextRelations   relationships
     */
    public ExportedSystem(final String label, final int formatVersion, final List<Participant> participants,
            final List<InterfaceLink> interfaceRelations, final List<ContextLink> contextRelations) {
        this(label, formatVersion, participants, interfaceRelations, contextRelations, null, null);
    }

    /**
     * Conceptual dependency: an application, or one of its bounded contexts, uses concepts of another system.
     *
     * @param from          using application
     * @param fromPartition using bounded context; empty for the application as a whole
     * @param to            owner of the concepts
     * @param concepts      the concepts, joined by comma
     */
    public record ConceptLink(String from, String fromPartition, String to, String concepts)
            implements Comparable<ConceptLink> {

        /**
         * Normalises the components.
         *
         * @param from          not {@code null}
         * @param fromPartition part; {@code null} becomes empty
         * @param to            not {@code null}
         * @param concepts      concepts; {@code null} becomes empty
         */
        public ConceptLink {
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(to, "to");
            fromPartition = fromPartition == null ? "" : fromPartition;
            concepts = concepts == null ? "" : concepts;
        }

        /**
         * Orders by using application and bounded context and the owner.
         *
         * @param other other dependency
         * @return the order
         */
        @Override
        public int compareTo(final ConceptLink other) {
            return Comparator.comparing(ConceptLink::from).thenComparing(ConceptLink::fromPartition)
                .thenComparing(ConceptLink::to).compare(this, other);
        }
    }

    /**
     * Application or external system of the overview.
     *
     * @param name  name
     * @param type  {@code application} or {@code external}
     * @param state for an application {@code analysed} or {@code not-analysed}, for an external system its kind
     */
    public record Participant(String name, String type, String state) {

        /**
         * Validates and normalises the components.
         *
         * @param name  not {@code null}
         * @param type  type; {@code null} becomes empty
         * @param state state; {@code null} becomes empty
         */
        public Participant {
            Objects.requireNonNull(name, "name");
            type = type == null ? "" : type;
            state = state == null ? "" : state;
        }

        /**
         * Describes type and state, e.g. {@code application, analysed}.
         *
         * @return the description
         */
        public String describe() {
            return state.isEmpty() ? type : type + ", " + state;
        }
    }

    /**
     * Connection from a client of one participant to an interface of another.
     *
     * @param from      calling participant
     * @param to        called participant
     * @param interfaceType qualified name of the called interface; {@code null} if not known
     * @param client    qualified name of the client; {@code null} if not known
     * @param source    {@code derived} or {@code declared}
     */
    public record InterfaceLink(String from, String to, String interfaceType, String client, String source)
            implements Comparable<InterfaceLink> {

        private static final Comparator<String> TEXT = Comparator.nullsFirst(Comparator.naturalOrder());

        private static final Comparator<InterfaceLink> ORDER = Comparator.comparing(InterfaceLink::from)
            .thenComparing(InterfaceLink::to).thenComparing(InterfaceLink::interfaceType, TEXT)
            .thenComparing(InterfaceLink::client, TEXT).thenComparing(InterfaceLink::source);

        /**
         * Validates and normalises the components.
         *
         * @param from          not {@code null}
         * @param to            not {@code null}
         * @param interfaceType interface or {@code null}
         * @param client        client or {@code null}
         * @param source        source; {@code null} becomes empty
         */
        public InterfaceLink {
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(to, "to");
            source = source == null ? "" : source;
        }

        /**
         * Returns the identity of the connection: ends, interface and client, without the source.
         *
         * @return the key
         */
        public InterfaceLink key() {
            return new InterfaceLink(from, to, interfaceType, client, "");
        }

        /**
         * Orders by the ends, the interface, the client and the source.
         *
         * @param other other connection
         * @return the order
         */
        @Override
        public int compareTo(final InterfaceLink other) {
            return ORDER.compare(this, other);
        }
    }

    /**
     * Relationship of the context map.
     *
     * @param downstream downstream participant
     * @param upstream   upstream participant
     * @param kind       kind, e.g. {@code conformist}; {@code null} if none
     * @param kindOrigin {@code declared}, {@code suggested} or {@code none}
     */
    public record ContextLink(String downstream, String upstream, String kind, String kindOrigin)
            implements Comparable<ContextLink> {

        private static final Comparator<ContextLink> ORDER = Comparator.comparing(ContextLink::downstream)
            .thenComparing(ContextLink::upstream);

        /**
         * Validates and normalises the components.
         *
         * @param downstream not {@code null}
         * @param upstream   not {@code null}
         * @param kind       kind; blank becomes {@code null}
         * @param kindOrigin origin; {@code null} becomes {@code none}
         */
        public ContextLink {
            Objects.requireNonNull(downstream, "downstream");
            Objects.requireNonNull(upstream, "upstream");
            kind = kind == null || kind.isBlank() ? null : kind;
            kindOrigin = kindOrigin == null || kindOrigin.isBlank() ? "none" : kindOrigin;
        }

        /**
         * Describes the kind with its origin, e.g. {@code conformist (declared)}.
         *
         * @return the description; {@code –} without kind
         */
        public String describeKind() {
            return kind == null ? "–" : kind + " (" + kindOrigin + ")";
        }

        /**
         * Orders by downstream and upstream participant.
         *
         * @param other other relationship
         * @return the order
         */
        @Override
        public int compareTo(final ContextLink other) {
            return ORDER.compare(this, other);
        }
    }
}
