package de.kimmlingen.dddlens.domain.adapter;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Comparator;
import java.util.Objects;

/**
 * Two extensions describe the same element of the code differently, e.g. the endpoint of one method; the description
 * of the first extension counts.
 *
 * @param type         the type of the element
 * @param member       the element, e.g. the name of a method
 * @param first        what the first extension says
 * @param firstSource  identifier of the first extension
 * @param second       what the other extension says
 * @param secondSource identifier of the other extension
 */
public record FactConflict(TypeRef type, String member, String first, String firstSource, String second,
        String secondSource) implements Comparable<FactConflict> {

    private static final Comparator<FactConflict> ORDER = Comparator.comparing(FactConflict::type)
        .thenComparing(FactConflict::member).thenComparing(FactConflict::secondSource)
        .thenComparing(FactConflict::second);

    /**
     * Checks the components.
     *
     * @param type         type; not {@code null}
     * @param member       element; not {@code null}
     * @param first        first description; not {@code null}
     * @param firstSource  first extension; not {@code null}
     * @param second       other description; not {@code null}
     * @param secondSource other extension; not {@code null}
     */
    public FactConflict {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(member, "member");
        Objects.requireNonNull(first, "first");
        Objects.requireNonNull(firstSource, "firstSource");
        Objects.requireNonNull(second, "second");
        Objects.requireNonNull(secondSource, "secondSource");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int compareTo(final FactConflict other) {
        return ORDER.compare(this, other);
    }
}
