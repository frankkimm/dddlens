package de.kimmlingen.dddlens.domain.adapter;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * Where a channel ends at the broker: the address, how the broker hands a message on, per profile, and for a
 * receiver its queue or subscription. The terms are general; a technology maps its own onto them, e.g. a broker's
 * routing types or fully qualified queue names.
 *
 * @param address      the address the sender sends to and the receiver reads from; {@code null} if unknown
 * @param distribution how messages are handed on, per profile ({@link ConfigurationValue#DEFAULT_PROFILE} without
 *                     profile); a missing profile is open
 * @param subscription queue or subscription of a receiver below the address; {@code null} if it reads the address
 *                     itself or is a sender
 * @param choice       the configuration value the distribution depends on, or {@code null} if it is fixed in code
 * @param separator    the text between address and subscription where the technology names both in one, e.g. in a
 *                     fully qualified queue name; {@code null} if it does not
 */
public record Destination(String address, Map<String, Distribution> distribution, String subscription,
        Choice choice, String separator) {

    /**
     * Copies the distribution, sorted by profile; a blank address, subscription or separator becomes {@code null}.
     * Without a distribution it follows from the choice.
     *
     * @param address      address or {@code null}
     * @param distribution {@code null} becomes empty
     * @param subscription subscription or {@code null}
     * @param choice       choice or {@code null}
     * @param separator    separator or {@code null}
     */
    public Destination {
        address = address == null || address.isBlank() ? null : address.strip();
        subscription = subscription == null || subscription.isBlank() ? null : subscription.strip();
        separator = separator == null || separator.isEmpty() ? null : separator;
        final Map<String, Distribution> sorted = new TreeMap<>();
        if (distribution != null) {
            distribution.forEach((profile, kind) -> {
                if (kind != null) {
                    sorted.put(profile == null ? ConfigurationValue.DEFAULT_PROFILE : profile, kind);
                }
            });
        }
        if (sorted.isEmpty() && choice != null) {
            sorted.putAll(choice.distribution());
        }
        distribution = Collections.unmodifiableMap(sorted);
    }

    /**
     * Creates a destination whose distribution is fixed in code.
     *
     * @param address      address or {@code null}
     * @param distribution distribution per profile or {@code null}
     * @param subscription subscription or {@code null}
     */
    public Destination(final String address, final Map<String, Distribution> distribution,
            final String subscription) {
        this(address, distribution, subscription, null, null);
    }

    /**
     * Creates a destination whose name holds no subscription.
     *
     * @param address      address or {@code null}
     * @param distribution distribution per profile or {@code null}
     * @param subscription subscription or {@code null}
     * @param choice       choice or {@code null}
     */
    public Destination(final String address, final Map<String, Distribution> distribution,
            final String subscription, final Choice choice) {
        this(address, distribution, subscription, choice, null);
    }

    /**
     * Creates a destination of a technology that names address and subscription in one text.
     *
     * @param separator the text between both
     * @return the destination, without address and distribution
     */
    public static Destination qualified(final String separator) {
        return new Destination(null, null, null, null, separator);
    }

    /**
     * Returns the address part of a name of the channel.
     *
     * @param name the name, e.g. a value of the configuration
     * @return the part before the separator; the name itself without separator
     */
    public String addressOf(final String name) {
        if (separator == null || name == null) {
            return name;
        }
        final int at = name.indexOf(separator);
        return at < 0 ? name : name.substring(0, at);
    }

    /**
     * Returns the subscription part of a name of the channel.
     *
     * @param name the name
     * @return the part after the separator; {@code null} without
     */
    public String subscriptionOf(final String name) {
        if (separator == null || name == null) {
            return null;
        }
        final int at = name.indexOf(separator);
        return at < 0 || at + separator.length() >= name.length() ? null : name.substring(at + separator.length());
    }

    /**
     * Creates a destination with one distribution for all profiles.
     *
     * @param address      address or {@code null}
     * @param distribution distribution or {@code null} if open
     * @return the destination
     */
    public static Destination of(final String address, final Distribution distribution) {
        return new Destination(address, distribution == null ? Map.of()
            : Map.of(ConfigurationValue.DEFAULT_PROFILE, distribution), null);
    }

    /**
     * Returns the distributions of all profiles.
     *
     * @return the distinct distributions; empty if open
     */
    public Set<Distribution> distributions() {
        return distribution.isEmpty() ? Set.of() : EnumSet.copyOf(distribution.values());
    }

    /**
     * Tells whether the distribution depends on the profile.
     *
     * @return {@code true} if profiles differ
     */
    public boolean dependsOnProfile() {
        return distributions().size() > 1;
    }

    /**
     * Returns the same destination with a subscription.
     *
     * @param queue the queue or subscription
     * @return the destination
     */
    public Destination withSubscription(final String queue) {
        return new Destination(address, distribution, queue, choice, separator);
    }

    /**
     * Returns the same destination with the values the configuration gives the key of its choice; the distribution
     * follows anew from them.
     *
     * @param setting the values of the key
     * @return the destination; unchanged without choice
     */
    public Destination withSetting(final ConfigurationValue setting) {
        if (choice == null) {
            return this;
        }
        final Choice resolved = choice.withSetting(setting);
        return new Destination(address, null, subscription, resolved, separator);
    }

    /**
     * A distribution that depends on a configuration value: one distribution where the value equals a constant, the
     * other where it differs.
     *
     * @param setting   the key with its values per profile
     * @param value     the value compared with
     * @param whenEqual distribution where the value of a profile equals {@code value}
     * @param otherwise distribution where it differs
     */
    public record Choice(ConfigurationValue setting, String value, Distribution whenEqual, Distribution otherwise) {

        /**
         * Validates the components.
         *
         * @param setting   not {@code null}
         * @param value     not {@code null}
         * @param whenEqual not {@code null}
         * @param otherwise not {@code null}
         */
        public Choice {
            Objects.requireNonNull(setting, "setting");
            Objects.requireNonNull(value, "value");
            Objects.requireNonNull(whenEqual, "whenEqual");
            Objects.requireNonNull(otherwise, "otherwise");
        }

        /**
         * The distribution per profile with a fixed value; a profile whose value is read from the environment stays
         * open.
         *
         * @return distribution per profile
         */
        public Map<String, Distribution> distribution() {
            final Map<String, Distribution> result = new TreeMap<>();
            setting.values().forEach((profile, text) -> {
                if (!text.isEmpty() && !ConfigurationValue.variable(text)) {
                    result.put(profile, text.equals(value) ? whenEqual : otherwise);
                }
            });
            return result;
        }

        /**
         * Returns the choice with further values of its key, e.g. from the configuration files; these come first.
         *
         * @param more the values of the key
         * @return the choice
         */
        public Choice withSetting(final ConfigurationValue more) {
            if (more == null || !more.key().equals(setting.key())) {
                return this;
            }
            return new Choice(more.with(setting.values()), value, whenEqual, otherwise);
        }
    }

    /**
     * How a broker hands messages of an address on.
     */
    public enum Distribution {

        /** Each message goes to one receiver; receivers of the address compete. */
        POINT_TO_POINT,

        /** Each message goes to every subscription of the address. */
        PUBLISH_SUBSCRIBE;

        /**
         * Name for exports and reports.
         *
         * @return the name in lower case with hyphens, e.g. {@code point-to-point}
         */
        public String label() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }
    }
}
