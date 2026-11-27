package de.kimmlingen.dddlens.domain.history;

import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Key figures of one state of an application, read from its model export.
 *
 * @param types            types in scope
 * @param withoutRole      types without any role
 * @param findings         findings by severity, e.g. {@code ERROR}, {@code WARNING}, {@code INFO}
 * @param aggregates       aggregate roots
 * @param largestAggregate types of the largest aggregate, root included; 0 without aggregates
 * @param aggregateTypes   types in all aggregates, roots included
 * @param ports            ports, also repositories and outbound services
 * @param adapters         adapters by role or found in the code
 * @param useCases         use cases
 * @param interfaces       offered and used interfaces
 */
public record Metrics(int types, int withoutRole, SortedMap<String, Integer> findings, int aggregates,
        int largestAggregate, int aggregateTypes, int ports, int adapters, int useCases, int interfaces) {

    /**
     * Copies the findings.
     *
     * @param types            not negative
     * @param withoutRole      not negative
     * @param findings         not {@code null}; copied
     * @param aggregates       not negative
     * @param largestAggregate not negative
     * @param aggregateTypes   not negative
     * @param ports            not negative
     * @param adapters         not negative
     * @param useCases         not negative
     * @param interfaces       not negative
     */
    public Metrics {
        findings = new TreeMap<>(Objects.requireNonNull(findings, "findings"));
    }

    /**
     * Returns the number of all findings.
     *
     * @return the sum over all severities
     */
    public int allFindings() {
        return findings.values().stream().mapToInt(Integer::intValue).sum();
    }
}
