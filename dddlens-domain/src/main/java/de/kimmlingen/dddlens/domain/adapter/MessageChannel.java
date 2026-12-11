package de.kimmlingen.dddlens.domain.adapter;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Message channel an application sends to or receives from.
 *
 * @param name          name of the destination: as it stands in the code, e.g. a queue or topic, or the key of the
 *                      configuration it is read from; {@code null} if it is only known at run time
 * @param technology    messaging technology
 * @param flow          whether the application receives or sends
 * @param type          class that receives or sends
 * @param method        method that receives or sends, or {@code null} if the class as a whole receives
 * @param source        where the name comes from; {@code null} without name
 * @param configuration key of the configuration the name is read from, with its values; {@code null} if the name is
 *                      no key
 * @param destination   address, distribution and subscription at the broker; {@code null} if unknown
 * @param messageTypes  types of the messages sent or received, as far as the code shows them
 */
public record MessageChannel(String name, Technology technology, Flow flow, TypeRef type, String method,
        NameSource source, ConfigurationValue configuration, Destination destination, List<TypeRef> messageTypes)
        implements Comparable<MessageChannel> {

    private static final Comparator<MessageChannel> ORDER = Comparator
        .comparing((MessageChannel channel) -> channel.name() == null ? "" : channel.name())
        .thenComparing(MessageChannel::technology).thenComparing(MessageChannel::flow)
        .thenComparing(MessageChannel::type)
        .thenComparing(channel -> channel.method() == null ? "" : channel.method());

    /**
     * Validates the components; a blank name becomes {@code null}, a channel with configuration but without name
     * takes the key, and the source follows the name if it is missing.
     *
     * @param name          name or {@code null}
     * @param technology    technology
     * @param flow          flow
     * @param type          receiving or sending class
     * @param method        method or {@code null}
     * @param source        source or {@code null}
     * @param configuration configuration or {@code null}
     * @param destination   destination or {@code null}
     * @param messageTypes  {@code null} becomes empty
     */
    public MessageChannel {
        name = name == null || name.isBlank() ? null : name.strip();
        Objects.requireNonNull(technology, "technology");
        Objects.requireNonNull(flow, "flow");
        Objects.requireNonNull(type, "type");
        if (name == null && configuration != null) {
            name = configuration.key();
        }
        if (name == null) {
            source = null;
        } else if (source == null) {
            source = configuration == null ? NameSource.CODE : NameSource.CONFIGURATION;
        }
        messageTypes = messageTypes == null ? List.of() : List.copyOf(new LinkedHashSet<>(messageTypes));
    }

    /**
     * Creates a channel whose name stands in the code, without destination and message types.
     *
     * @param name       name or {@code null}
     * @param technology technology
     * @param flow       flow
     * @param type       receiving or sending class
     * @param method     method or {@code null}
     */
    public MessageChannel(final String name, final Technology technology, final Flow flow, final TypeRef type,
            final String method) {
        this(name, technology, flow, type, method, null, null, null, List.of());
    }

    /**
     * Creates a channel whose name is read from the configuration.
     *
     * @param configuration the key and its values
     * @param technology    technology
     * @param flow          flow
     * @param type          receiving or sending class
     * @param method        method or {@code null}
     * @return the channel
     */
    public static MessageChannel configured(final ConfigurationValue configuration, final Technology technology,
            final Flow flow, final TypeRef type, final String method) {
        return new MessageChannel(configuration.key(), technology, flow, type, method, NameSource.CONFIGURATION,
            configuration, null, List.of());
    }

    /**
     * Creates a channel from the text the code names its destination with: a placeholder of a configuration key
     * such as {@code ${orders.topic}} makes a channel named by that key, any other text a channel of that name.
     *
     * @param text       the text or {@code null}
     * @param technology technology
     * @param flow       flow
     * @param type       receiving or sending class
     * @param method     method or {@code null}
     * @return the channel
     */
    public static MessageChannel of(final String text, final Technology technology, final Flow flow,
            final TypeRef type, final String method) {
        return ConfigurationValue.placeholder(text)
            .map(configuration -> configured(configuration, technology, flow, type, method))
            .orElseGet(() -> new MessageChannel(text, technology, flow, type, method));
    }

    /**
     * Whether the name of the channel is known.
     *
     * @return {@code true} with a name
     */
    public boolean named() {
        return name != null;
    }

    /**
     * Names under which other applications may know the channel: its name and, for a key of the configuration, the
     * fixed values of that key. Where the technology names address and subscription in one text, only the address
     * counts.
     *
     * @return the names; empty without name
     */
    public Set<String> knownNames() {
        final Set<String> names = new LinkedHashSet<>();
        for (final String text : rawNames()) {
            names.add(destination == null ? text : destination.addressOf(text));
        }
        return names;
    }

    /**
     * The queues or subscriptions a receiver reads through: from its destination or from the names that hold them.
     *
     * @return the subscriptions, sorted; empty if it reads the address itself
     */
    public Set<String> subscriptions() {
        final Set<String> result = new java.util.TreeSet<>();
        if (destination != null) {
            if (destination.subscription() != null) {
                result.add(destination.subscription());
            }
            rawNames().stream().map(destination::subscriptionOf).filter(java.util.Objects::nonNull)
                .forEach(result::add);
        }
        return result;
    }

    private Set<String> rawNames() {
        final Set<String> names = new LinkedHashSet<>();
        if (name != null) {
            names.add(name);
        }
        if (configuration != null) {
            names.addAll(configuration.fixedValues());
        }
        return names;
    }

    /**
     * Returns the channel with values of its configuration key.
     *
     * @param value the key with its values
     * @return the channel
     */
    public MessageChannel withConfiguration(final ConfigurationValue value) {
        return new MessageChannel(name, technology, flow, type, method, source, value, destination, messageTypes);
    }

    /**
     * Returns the channel with a destination.
     *
     * @param target the destination
     * @return the channel
     */
    public MessageChannel withDestination(final Destination target) {
        return new MessageChannel(name, technology, flow, type, method, source, configuration, target, messageTypes);
    }

    /**
     * Returns the channel with further message types.
     *
     * @param types the types
     * @return the channel with its own and these types
     */
    public MessageChannel withMessageTypes(final List<TypeRef> types) {
        final Set<TypeRef> all = new LinkedHashSet<>(messageTypes);
        all.addAll(types);
        return new MessageChannel(name, technology, flow, type, method, source, configuration, destination,
            List.copyOf(all));
    }

    /**
     * Where the channel is used, for reports: {@code Class#method} or the class.
     *
     * @return the location
     */
    public String location() {
        return method == null ? type.qualifiedName() : type.qualifiedName() + "#" + method;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int compareTo(final MessageChannel other) {
        return ORDER.compare(this, other);
    }

    /**
     * Messaging technology, named by the technology that recognised the channel; dddlens itself knows none.
     *
     * @param name the name in upper case, e.g. {@code KAFKA}
     */
    public record Technology(String name) implements Comparable<Technology> {

        /** A technology no extension named, e.g. in an export without one. */
        public static final Technology UNKNOWN = new Technology("UNKNOWN");

        /**
         * Normalises the name to upper case.
         *
         * @param name the name; not blank
         */
        public Technology {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("a messaging technology needs a name");
            }
            name = name.strip().toUpperCase(Locale.ROOT);
        }

        /**
         * Name for exports.
         *
         * @return the name in lower case
         */
        public String label() {
            return name.toLowerCase(Locale.ROOT);
        }

        /**
         * Finds a technology by its label.
         *
         * @param label the label, case-insensitive; blank or {@code null} gives {@link #UNKNOWN}
         * @return the technology
         */
        public static Technology ofLabel(final String label) {
            return label == null || label.isBlank() ? UNKNOWN : new Technology(label);
        }

        /**
         * Finds a technology by its name as {@link #toString()} writes it.
         *
         * @param name the name, e.g. {@code KAFKA}
         * @return the technology
         */
        public static Technology valueOf(final String name) {
            return new Technology(name);
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public int compareTo(final Technology other) {
            return name.compareTo(other.name);
        }

        /**
         * Returns the name in upper case.
         *
         * @return e.g. {@code KAFKA}
         */
        @Override
        public String toString() {
            return name;
        }
    }

    /**
     * Whether an application receives from or sends to a channel.
     */
    public enum Flow {

        /** The application receives. */
        IN,

        /** The application sends. */
        OUT;

        /**
         * Name for exports.
         *
         * @return the name in lower case
         */
        public String label() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * Where the name of a channel comes from.
     */
    public enum NameSource {

        /** A text in the code: a constant, an annotation or a resource name. */
        CODE,

        /** A key of the configuration of the application. */
        CONFIGURATION,

        /** The workspace file. */
        WORKSPACE;

        /**
         * Name for exports.
         *
         * @return the name in lower case
         */
        public String label() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
