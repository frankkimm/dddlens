package de.kimmlingen.dddlens.domain.analysis;

import java.util.Comparator;
import java.util.Objects;

/**
 * A sign that speaks for a role of a type.
 *
 * @param kind   kind of the sign
 * @param value  what was found, e.g. {@code application.port.in..}, {@code UseCase} or
 *               {@code jakarta.persistence.Entity}
 * @param detail explanation, e.g. {@code loaded and saved by OrderRepository}; empty if the value says it all
 */
public record Evidence(EvidenceKind kind, String value, String detail) implements Comparable<Evidence> {

    /**
     * Sign of a class that serves an inbound interface, e.g. by a web annotation of its own or of a supertype, outside
     * the packages of adapters; the run reports it, so that the package can be named in the configuration.
     */
    public static final Evidence OUTSIDE_ADAPTER_PACKAGE = new Evidence(EvidenceKind.ANNOTATION,
        "inbound annotation outside the adapter packages", null);

    private static final Comparator<Evidence> ORDER = Comparator.comparing(Evidence::kind)
        .thenComparing(Evidence::value).thenComparing(Evidence::detail);

    /**
     * Validates the sign.
     *
     * @param kind   not {@code null}
     * @param value  not blank
     * @param detail {@code null} becomes empty
     */
    public Evidence {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(value, "value");
        if (value.isBlank()) {
            throw new IllegalArgumentException("evidence needs a value");
        }
        detail = detail == null ? "" : detail;
    }

    /**
     * Creates a sign without explanation.
     *
     * @param kind  kind of the sign
     * @param value what was found
     * @return the sign
     */
    public static Evidence of(final EvidenceKind kind, final String value) {
        return new Evidence(kind, value, null);
    }

    /**
     * Describes the sign in one line, e.g. {@code SIGNATURE single method}.
     *
     * @return kind, value and, if present, the explanation
     */
    public String describe() {
        return kind + " " + value + (detail.isEmpty() ? "" : " (" + detail + ")");
    }

    /**
     * Orders by kind, value and explanation.
     *
     * @param other the other sign
     * @return the comparison
     */
    @Override
    public int compareTo(final Evidence other) {
        return ORDER.compare(this, other);
    }
}
