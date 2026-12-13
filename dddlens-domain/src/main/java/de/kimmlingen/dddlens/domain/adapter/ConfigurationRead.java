package de.kimmlingen.dddlens.domain.adapter;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * A key of the configuration the code of an application reads, e.g. through {@code @ConfigProperty}, Spring
 * {@code @Value} or a {@code @ConfigMapping} interface, with the default the code names and the places that read it.
 *
 * @param setting      the key, e.g. {@code orders.timeout}, with its values per profile from the configuration files
 *                     of the application; without values if they name it nowhere
 * @param codeDefault  the default the code names, {@code null} if it names none; then the key needs a value from the
 *                     files or the environment
 * @param readers      the members that read the key, sorted; empty for a key only the files name with a placeholder
 */
public record ConfigurationRead(ConfigurationValue setting, String codeDefault, List<Reader> readers)
        implements Comparable<ConfigurationRead> {

    /**
     * Validates the key and sorts the readers.
     *
     * @param setting     not {@code null}
     * @param codeDefault default or {@code null}
     * @param readers     {@code null} becomes empty
     */
    public ConfigurationRead {
        Objects.requireNonNull(setting, "setting");
        readers = readers == null ? List.of() : readers.stream().distinct().sorted().toList();
    }

    /**
     * Creates the read of a key whose values in the files are not known yet.
     *
     * @param key         not blank
     * @param codeDefault default or {@code null}
     * @param readers     {@code null} becomes empty
     */
    public ConfigurationRead(final String key, final String codeDefault, final List<Reader> readers) {
        this(ConfigurationValue.of(key), codeDefault, readers);
    }

    /**
     * The key.
     *
     * @return the key, e.g. {@code orders.timeout}
     */
    public String key() {
        return setting.key();
    }

    /**
     * Returns the read with the values of the configuration files.
     *
     * @param values the key with its values per profile
     * @return the read
     */
    public ConfigurationRead withValues(final ConfigurationValue values) {
        return new ConfigurationRead(values, codeDefault, readers);
    }

    /**
     * Merges two reads of the same key: the readers of both, the first default the code names.
     *
     * @param other another read of the key
     * @return the merged read
     */
    public ConfigurationRead merge(final ConfigurationRead other) {
        final List<Reader> all = new java.util.ArrayList<>(readers);
        all.addAll(other.readers());
        return new ConfigurationRead(setting.values().isEmpty() ? other.setting() : setting,
            codeDefault != null ? codeDefault : other.codeDefault(), all);
    }

    @Override
    public int compareTo(final ConfigurationRead other) {
        return key().compareTo(other.key());
    }

    /**
     * A member that reads a key: a field, a parameter or a method of a mapping interface.
     *
     * @param type   the class
     * @param member the field, parameter or method, e.g. {@code timeout} or {@code <init>(timeout)}
     */
    public record Reader(TypeRef type, String member) implements Comparable<Reader> {

        /**
         * Validates the components.
         *
         * @param type   not {@code null}
         * @param member not {@code null}
         */
        public Reader {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(member, "member");
        }

        /**
         * The reader as the pages name it, e.g. {@code OrderClient.timeout}.
         *
         * @return the simple name of the class and the member
         */
        public String label() {
            return type.simpleName() + "." + member;
        }

        @Override
        public int compareTo(final Reader other) {
            return Comparator.comparing((Reader reader) -> reader.type().qualifiedName())
                .thenComparing(Reader::member).compare(this, other);
        }
    }
}
