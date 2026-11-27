package de.kimmlingen.dddlens.domain.diff;

import java.util.List;

/**
 * The differences of the parts, use cases and interfaces of an application between two states, beside the
 * differences of its types and relations in {@link ModelDiff}.
 *
 * @param parts      parts that differ
 * @param useCases   use cases that differ, by entry
 * @param interfaces offered and used interfaces that differ, by type
 */
public record ViewsDiff(List<ElementChange> parts, List<ElementChange> useCases, List<ElementChange> interfaces) {

    /**
     * Copies the lists.
     *
     * @param parts      {@code null} becomes empty
     * @param useCases   {@code null} becomes empty
     * @param interfaces {@code null} becomes empty
     */
    public ViewsDiff {
        parts = parts == null ? List.of() : List.copyOf(parts);
        useCases = useCases == null ? List.of() : List.copyOf(useCases);
        interfaces = interfaces == null ? List.of() : List.copyOf(interfaces);
    }

    /**
     * Tells whether nothing differs.
     *
     * @return {@code true} without any change
     */
    public boolean isEmpty() {
        return parts.isEmpty() && useCases.isEmpty() && interfaces.isEmpty();
    }
}
