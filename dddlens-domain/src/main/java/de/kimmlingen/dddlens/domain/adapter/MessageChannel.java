package de.kimmlingen.dddlens.domain.adapter;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Comparator;
import java.util.Locale;
import java.util.Objects;

/**
 * Message channel an application sends to or receives from.
 *
 * @param name       name of the destination as it stands in the code, e.g. a queue or topic; {@code null} if it is
 *                   only known at run time
 * @param technology messaging technology
 * @param flow       whether the application receives or sends
 * @param type       class that receives or sends
 * @param method     method that receives or sends, or {@code null} if the class as a whole receives
 */
public record MessageChannel(String name, Technology technology, Flow flow, TypeRef type, String method)
        implements Comparable<MessageChannel> {

    private static final Comparator<MessageChannel> ORDER = Comparator
        .comparing((MessageChannel channel) -> channel.name() == null ? "" : channel.name())
        .thenComparing(MessageChannel::technology).thenComparing(MessageChannel::flow)
        .thenComparing(MessageChannel::type)
        .thenComparing(channel -> channel.method() == null ? "" : channel.method());

    /**
     * Validates the components; a blank name becomes {@code null}.
     *
     * @param name       name or {@code null}
     * @param technology technology
     * @param flow       flow
     * @param type       receiving or sending class
     * @param method     method or {@code null}
     */
    public MessageChannel {
        name = name == null || name.isBlank() ? null : name.strip();
        Objects.requireNonNull(technology, "technology");
        Objects.requireNonNull(flow, "flow");
        Objects.requireNonNull(type, "type");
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
     * Messaging technology.
     */
    public enum Technology {

        /** Jakarta or Java Messaging, also through Spring JMS. */
        JMS,

        /** Apache Kafka, also through Spring Kafka. */
        KAFKA,

        /** RabbitMQ through Spring AMQP. */
        RABBIT;

        /**
         * Name for exports.
         *
         * @return the name in lower case
         */
        public String label() {
            return name().toLowerCase(Locale.ROOT);
        }

        /**
         * Finds a technology by its label.
         *
         * @param label the label, case-insensitive
         * @return the technology; {@link #JMS} if unknown
         */
        public static Technology ofLabel(final String label) {
            for (final Technology technology : values()) {
                if (technology.label().equalsIgnoreCase(label == null ? "" : label.strip())) {
                    return technology;
                }
            }
            return JMS;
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
}
