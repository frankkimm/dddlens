package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Comparator;
import java.util.Objects;

/**
 * A use of one type by another, the evidence of a relationship between parts or of a conceptual dependency.
 *
 * @param from the using type
 * @param to   the used type
 * @param kind how it is used
 */
public record UsageEvidence(TypeRef from, TypeRef to, Kind kind) implements Comparable<UsageEvidence> {

    private static final Comparator<UsageEvidence> ORDER = Comparator.comparing(UsageEvidence::from)
        .thenComparing(UsageEvidence::to).thenComparing(UsageEvidence::kind);

    /**
     * How a type uses another.
     */
    public enum Kind {

        /** Type of a field. */
        FIELD,

        /** Parameter or return type of a method. */
        SIGNATURE,

        /** A method of the other type is called. */
        CALL,

        /** Supertype or its type argument. */
        SUPERTYPE,

        /** Reference in the details of a role, e.g. the aggregate of a repository. */
        DETAIL
    }

    /**
     * Validates the components.
     *
     * @param from not {@code null}
     * @param to   not {@code null}
     * @param kind not {@code null}
     */
    public UsageEvidence {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(kind, "kind");
    }

    /**
     * Orders by using type, used type and kind.
     *
     * @param other other evidence
     * @return the order
     */
    @Override
    public int compareTo(final UsageEvidence other) {
        return ORDER.compare(this, other);
    }
}
