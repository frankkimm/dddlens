package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Applies the access set in the configuration to the steps of the port methods: an exception for a table before the
 * access of the method before the access derived from method names. {@link ConfiguredAccess#NONE} leaves the table
 * out for the method. Entries that match no method of a port, or name a table the method does not reach, are findings.
 */
public final class AccessOverrideService {

    /**
     * The steps with the access applied and the findings of entries that took no effect.
     *
     * @param steps    the steps of the port methods
     * @param findings entries without effect
     */
    public record Applied(List<RimFacts.PortStep> steps, List<Finding> findings) {

        /**
         * Copies the lists.
         *
         * @param steps    steps; required
         * @param findings findings; required
         */
        public Applied {
            steps = List.copyOf(steps);
            findings = List.copyOf(findings);
        }
    }

    /**
     * Applies the settings.
     *
     * @param steps     the steps of the port methods, with the access derived from names
     * @param overrides the settings of the configuration
     * @return the steps with the settings applied and the findings
     */
    public Applied apply(final List<RimFacts.PortStep> steps, final List<AccessOverride> overrides) {
        Objects.requireNonNull(steps, "steps");
        Objects.requireNonNull(overrides, "overrides");
        if (overrides.isEmpty()) {
            return new Applied(steps, List.of());
        }
        final Set<AccessOverride> matched = new LinkedHashSet<>();
        final Set<String> reached = new LinkedHashSet<>();
        final List<RimFacts.PortStep> result = new ArrayList<>();
        for (final RimFacts.PortStep step : steps) {
            final AccessOverride override = overrides.stream()
                .filter(candidate -> candidate.port().equals(step.port()) && candidate.method().equals(step.method()))
                .findFirst().orElse(null);
            if (override == null) {
                result.add(step);
                continue;
            }
            matched.add(override);
            final List<Endpoint> endpoints = new ArrayList<>();
            for (final Endpoint endpoint : step.endpoints()) {
                if (endpoint.kind() != EndpointKind.TABLE) {
                    endpoints.add(endpoint);
                    continue;
                }
                reached.add(override.entry() + "|" + endpoint.name());
                final ConfiguredAccess access = override.accessTo(endpoint.name());
                if (access == null) {
                    endpoints.add(endpoint);
                } else if (access != ConfiguredAccess.NONE) {
                    endpoints.add(new Endpoint(endpoint.kind(), endpoint.name(), endpoint.detail(), access.access(),
                        true));
                }
            }
            result.add(new RimFacts.PortStep(step.port(), step.method(), step.adapter(), step.persistence(),
                endpoints, step.calls()));
        }
        final List<Finding> findings = new ArrayList<>();
        for (final AccessOverride override : overrides) {
            if (!matched.contains(override)) {
                findings.add(Finding.of(FindingCategory.ACCESS_WITHOUT_METHOD, override.port(), override.entry()));
                continue;
            }
            for (final String table : override.tables().keySet()) {
                if (!reached.contains(override.entry() + "|" + table)) {
                    findings.add(Finding.of(FindingCategory.ACCESS_WITHOUT_TABLE, override.port(),
                        override.entry(), table));
                }
            }
        }
        return new Applied(result, findings);
    }
}
