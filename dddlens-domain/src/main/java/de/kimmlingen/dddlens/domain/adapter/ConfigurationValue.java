package de.kimmlingen.dddlens.domain.adapter;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A key of the configuration of an application and its values per profile as the configuration files write them. A
 * value read from an environment variable stays such, e.g. {@code ${ADDRESS}}; dddlens never resolves it.
 *
 * @param key    the key, e.g. {@code orders.topic}
 * @param values value per profile, the profile {@link #DEFAULT_PROFILE} for the value without profile; empty if the
 *               configuration files name the key nowhere
 * @param places where each value is written per profile, as {@code <file>:<line>}, e.g.
 *               {@code application.yaml:12}; empty if unknown. It does not take part in equality.
 */
public record ConfigurationValue(String key, Map<String, String> values, Map<String, String> places) {

    /** Profile of the values that apply without a profile. */
    public static final String DEFAULT_PROFILE = "";

    private static final Pattern PLACEHOLDER = Pattern.compile("^\\$\\{([^}:]+)(?::([^}]*))?}$");

    /**
     * Validates the key and copies the values, sorted by profile; an empty default of a placeholder is dropped, so
     * that {@code ${ADDRESS:}} becomes {@code ${ADDRESS}}.
     *
     * @param key    not blank
     * @param values {@code null} becomes empty
     * @param places {@code null} becomes empty
     */
    public ConfigurationValue {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("a configuration value needs a key");
        }
        key = key.strip();
        final Map<String, String> sorted = new TreeMap<>();
        if (values != null) {
            values.forEach((profile, value) -> sorted.put(profile == null ? DEFAULT_PROFILE : profile,
                value == null ? "" : withoutEmptyDefault(value.strip())));
        }
        values = Collections.unmodifiableMap(sorted);
        places = places == null ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(places));
    }

    /**
     * Creates a key with values whose places are not known.
     *
     * @param key    not blank
     * @param values {@code null} becomes empty
     */
    public ConfigurationValue(final String key, final Map<String, String> values) {
        this(key, values, null);
    }

    /**
     * Creates a key without known values.
     *
     * @param key the key
     * @return the configuration value
     */
    public static ConfigurationValue of(final String key) {
        return new ConfigurationValue(key, Map.of());
    }

    /**
     * Reads a placeholder of a key as code writes it, e.g. {@code ${orders.topic}} or {@code ${orders.topic:orders}};
     * a default in the placeholder counts as the value without profile.
     *
     * @param text the text
     * @return the configuration value; empty if the text is no placeholder
     */
    public static Optional<ConfigurationValue> placeholder(final String text) {
        if (text == null) {
            return Optional.empty();
        }
        final Matcher matcher = PLACEHOLDER.matcher(text.strip());
        if (!matcher.matches()) {
            return Optional.empty();
        }
        final String fallback = matcher.group(2);
        return Optional.of(new ConfigurationValue(matcher.group(1),
            fallback == null || fallback.isEmpty() ? Map.of() : Map.of(DEFAULT_PROFILE, fallback)));
    }

    /**
     * Adds values read elsewhere, e.g. from the configuration files; known values of this key stay.
     *
     * @param more values per profile
     * @return the configuration value with both
     */
    public ConfigurationValue with(final Map<String, String> more) {
        final Map<String, String> merged = new TreeMap<>(more == null ? Map.of() : more);
        merged.putAll(values);
        return new ConfigurationValue(key, merged, places);
    }

    /**
     * Returns the values that are fixed texts, not read from an environment variable or another key.
     *
     * @return the texts, in order of the profiles
     */
    public Set<String> fixedValues() {
        final Set<String> result = new LinkedHashSet<>();
        values.values().stream().filter(value -> !value.isEmpty() && !value.contains("${")).forEach(result::add);
        return result;
    }

    /**
     * Tells whether a value is read from an environment variable or another key.
     *
     * @param value the value
     * @return {@code true} for a placeholder
     */
    public static boolean variable(final String value) {
        return value != null && value.contains("${");
    }

    /**
     * Returns the key as code writes it in a placeholder.
     *
     * @return e.g. {@code ${orders.topic}}
     */
    public String asPlaceholder() {
        return "${" + key + "}";
    }

    private static String withoutEmptyDefault(final String value) {
        final Matcher matcher = PLACEHOLDER.matcher(value);
        if (matcher.matches() && matcher.group(2) != null && matcher.group(2).isEmpty()) {
            return "${" + matcher.group(1) + "}";
        }
        return value;
    }

    /**
     * Compares key and values; the places do not count, as the same value may be read from another copy of a file.
     *
     * @param other the other object
     * @return whether key and values are equal
     */
    @Override
    public boolean equals(final Object other) {
        return other instanceof ConfigurationValue value && key.equals(value.key) && values.equals(value.values);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int hashCode() {
        return 31 * key.hashCode() + values.hashCode();
    }
}
