package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.system.RelationKind;
import java.util.Objects;

/**
 * Kind of a relationship between two parts of an application, as declared in the configuration.
 *
 * @param from     downstream part
 * @param to       upstream part
 * @param kind     the kind
 * @param location position in the configuration file for messages
 */
public record DeclaredPartitionRelation(String from, String to, RelationKind kind, String location) {

    /**
     * Validates the components.
     *
     * @param from     not {@code null}
     * @param to       not {@code null}
     * @param kind     not {@code null}
     * @param location position; {@code null} becomes empty
     */
    public DeclaredPartitionRelation {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(kind, "kind");
        location = location == null ? "" : location;
    }
}
