package de.kimmlingen.dddlens.domain.system;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * Pattern of strategic DDD that describes the relationship between two bounded contexts.
 */
public enum RelationKind {

    /** Both contexts succeed or fail together and plan together. */
    PARTNERSHIP("Partnership"),

    /** Both contexts share a part of the model. */
    SHARED_KERNEL("Shared Kernel"),

    /** The upstream context plans with the needs of the downstream context. */
    CUSTOMER_SUPPLIER("Customer/Supplier"),

    /** The downstream context adopts the model of the upstream context as it is. */
    CONFORMIST("Conformist"),

    /** The downstream context translates the model of the upstream context into its own. */
    ANTICORRUPTION_LAYER("Anticorruption Layer"),

    /** The upstream context offers a protocol for all its users. */
    OPEN_HOST_SERVICE("Open Host Service"),

    /** The contexts exchange data in a documented, shared language. */
    PUBLISHED_LANGUAGE("Published Language");

    private final String label;

    RelationKind(final String label) {
        this.label = label;
    }

    /**
     * Name as written in the workspace file, e.g. {@code anticorruption-layer}.
     *
     * @return the name in kebab case
     */
    public String fileName() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /**
     * Name for diagrams and reports, e.g. {@code Anticorruption Layer}.
     *
     * @return the label
     */
    public String label() {
        return label;
    }

    /**
     * Finds a kind by its name in the workspace file.
     *
     * @param name name in kebab case, case-insensitive
     * @return the kind, if the name is known
     */
    public static Optional<RelationKind> ofFileName(final String name) {
        if (name == null) {
            return Optional.empty();
        }
        final String wanted = name.strip().toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(kind -> kind.fileName().equals(wanted)).findFirst();
    }

    /**
     * Names of all kinds as written in the workspace file.
     *
     * @return the names, comma separated
     */
    public static String fileNames() {
        return String.join(", ", Arrays.stream(values()).map(RelationKind::fileName).toList());
    }
}
