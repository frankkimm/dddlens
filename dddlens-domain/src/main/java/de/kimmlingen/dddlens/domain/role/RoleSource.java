package de.kimmlingen.dddlens.domain.role;

import java.util.Comparator;
import java.util.Objects;

/**
 * Origin of a role assignment.
 *
 * @param kind     kind of source
 * @param ref      reference within the source, e.g. the marker interface, the configuration path or the rule id
 * @param priority priority of a pattern rule (higher wins); 0 for other sources
 */
public record RoleSource(RoleSourceKind kind, String ref, int priority) implements Comparable<RoleSource> {

    /**
     * Natural order: by precedence, i.e. by kind, then by descending priority, then by reference.
     */
    private static final Comparator<RoleSource> PRECEDENCE = Comparator.comparing(RoleSource::kind)
        .thenComparing(RoleSource::priority, Comparator.reverseOrder())
        .thenComparing(RoleSource::ref);

    /**
     * Validates the components.
     *
     * @param kind     kind of source
     * @param ref      reference; {@code null} becomes empty
     * @param priority priority
     */
    public RoleSource {
        Objects.requireNonNull(kind, "kind");
        ref = ref == null ? "" : ref;
    }

    /**
     * Creates a source without priority.
     *
     * @param kind kind of source
     * @param ref  reference
     * @return the source
     */
    public static RoleSource of(final RoleSourceKind kind, final String ref) {
        return new RoleSource(kind, ref, 0);
    }

    /**
     * Tells whether this source has the same precedence as another, i.e. neither wins over the other.
     *
     * @param other the other source
     * @return {@code true} for the same kind and priority
     */
    public boolean samePrecedenceAs(final RoleSource other) {
        return kind == other.kind && priority == other.priority;
    }

    @Override
    public int compareTo(final RoleSource other) {
        return PRECEDENCE.compare(this, other);
    }

    @Override
    public String toString() {
        return kind + (ref.isEmpty() ? "" : " " + ref) + (kind == RoleSourceKind.YAML_RULE ? " (priority " + priority
            + ")" : "");
    }
}
