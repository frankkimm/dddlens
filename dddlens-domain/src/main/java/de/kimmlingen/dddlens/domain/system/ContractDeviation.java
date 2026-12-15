package de.kimmlingen.dddlens.domain.system;

import java.util.Comparator;
import java.util.Objects;

/**
 * A deviation of the code from a contract.
 *
 * @param kind        what deviates
 * @param application the application the deviation is about
 * @param subject     the operation of the specification or the endpoint of the code; empty if the deviation is about
 *                    the application as a whole
 */
public record ContractDeviation(DeviationKind kind, String application, String subject)
        implements Comparable<ContractDeviation> {

    private static final Comparator<ContractDeviation> ORDER = Comparator.comparing(ContractDeviation::kind)
        .thenComparing(ContractDeviation::application).thenComparing(ContractDeviation::subject);

    /**
     * Validates.
     *
     * @param kind        not {@code null}
     * @param application {@code null} becomes empty
     * @param subject     {@code null} becomes empty
     */
    public ContractDeviation {
        Objects.requireNonNull(kind, "kind");
        application = application == null ? "" : application;
        subject = subject == null ? "" : subject;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int compareTo(final ContractDeviation other) {
        return ORDER.compare(this, other);
    }
}
