package de.kimmlingen.dddlens.domain.deployment;

import de.kimmlingen.dddlens.domain.source.SourceLocation;
import java.util.List;
import java.util.Objects;

/**
 * The values a configuration property of an application gets per environment, and where each comes from.
 *
 * @param application name of the application
 * @param key         key of the property
 * @param values      the value per environment, in the order of the environments
 * @param channels    names of the channels the property names
 * @param readers     the places in the code that read the property, as {@code <class>#<member>}, e.g.
 *                    {@code com.example.OrderClient#timeout}; empty for a property only channels or a placeholder in
 *                    the configuration files name
 */
public record PropertyValues(String application, String key, List<EnvironmentValue> values, List<String> channels,
        List<String> readers) {

    /**
     * Creates the values of a property no code reads directly.
     *
     * @param application name of the application
     * @param key         key of the property
     * @param values      the value per environment
     * @param channels    names of the channels
     */
    public PropertyValues(final String application, final String key, final List<EnvironmentValue> values,
            final List<String> channels) {
        this(application, key, values, channels, null);
    }

    /**
     * Validates and copies.
     *
     * @param application not {@code null}
     * @param key         not {@code null}
     * @param values      {@code null} becomes empty
     * @param channels    {@code null} becomes empty
     * @param readers     {@code null} becomes empty
     */
    public PropertyValues {
        readers = readers == null ? List.of() : readers.stream().distinct().sorted().toList();
        Objects.requireNonNull(application, "application");
        Objects.requireNonNull(key, "key");
        values = values == null ? List.of() : List.copyOf(values);
        channels = channels == null ? List.of() : channels.stream().distinct().sorted().toList();
    }

    /**
     * The value of a property in one environment.
     *
     * @param environment name of the environment
     * @param profile     the profile of the configuration files that applies there
     * @param value       the value; {@code null} if it gets none or comes from a secret, whose values are never read
     * @param source      how the value reaches the property
     * @param variable    name of the environment variable it comes through; empty if none
     * @param holder      the configuration or secret and its key the variable is read from, e.g.
     *                    {@code ConfigMap/shipping queue}; empty if none
     * @param origins     the places in the files of values that set it, in the order they are applied: the last one
     *                    wins; empty if none is known
     * @param place       where the configuration files of the application write the value of the profile, as
     *                    {@code <file>:<line>}: the file by its path in the repository of the application where its
     *                    source is known, else by its name; empty if unknown or not written there
     * @param entries     the entries of the templates of the chart the value passes: the variable of the workload and
     *                    the key of the configuration; empty if none is known
     */
    public record EnvironmentValue(String environment, String profile, String value, Source source, String variable,
            String holder, List<SourceLocation> origins, String place, List<SourceLocation> entries) {

        /**
         * Validates and copies.
         *
         * @param environment not {@code null}
         * @param profile     {@code null} becomes empty
         * @param value       value or {@code null}
         * @param source      not {@code null}
         * @param variable    {@code null} becomes empty
         * @param holder      {@code null} becomes empty
         * @param origins     {@code null} becomes empty
         * @param place       {@code null} becomes empty
         * @param entries     {@code null} becomes empty
         */
        public EnvironmentValue {
            Objects.requireNonNull(environment, "environment");
            Objects.requireNonNull(source, "source");
            profile = profile == null ? "" : profile;
            variable = variable == null ? "" : variable;
            holder = holder == null ? "" : holder;
            origins = origins == null ? List.of() : List.copyOf(origins);
            place = place == null ? "" : place;
            entries = entries == null ? List.of() : List.copyOf(entries);
        }

        /**
         * Creates a value without known entries in the templates.
         *
         * @param environment name of the environment
         * @param profile     the profile
         * @param value       the value or {@code null}
         * @param source      how it reaches the property
         * @param variable    the variable or {@code null}
         * @param holder      the configuration or secret with key, or {@code null}
         * @param origins     the lines of the files of values, or {@code null}
         * @param place       the place in the configuration files, or {@code null}
         */
        public EnvironmentValue(final String environment, final String profile, final String value,
                final Source source, final String variable, final String holder, final List<SourceLocation> origins,
                final String place) {
            this(environment, profile, value, source, variable, holder, origins, place, null);
        }

        /**
         * Creates a value whose place in the configuration files is not known.
         *
         * @param environment name of the environment
         * @param profile     the profile
         * @param value       the value or {@code null}
         * @param source      how it reaches the property
         * @param variable    the variable or {@code null}
         * @param holder      the configuration or secret with key, or {@code null}
         * @param origins     the lines of the files of values, or {@code null}
         */
        public EnvironmentValue(final String environment, final String profile, final String value,
                final Source source, final String variable, final String holder, final List<SourceLocation> origins) {
            this(environment, profile, value, source, variable, holder, origins, null, null);
        }
    }

    /** How a value reaches a property. */
    public enum Source {

        /** A fixed environment variable of the workload. */
        VARIABLE,

        /** A key of a configuration the workload reads. */
        CONFIGURATION,

        /** A key of a secret; only its name is known. */
        SECRET,

        /** The configuration file of the application, as nothing in the environment sets it. */
        FILE,

        /** Nothing sets it; the code reads it with a default it names. */
        DEFAULT,

        /** Nothing sets it. */
        NONE
    }
}
