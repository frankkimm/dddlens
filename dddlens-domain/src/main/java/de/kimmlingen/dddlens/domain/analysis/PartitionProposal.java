package de.kimmlingen.dddlens.domain.analysis;

import java.util.List;
import java.util.Objects;

/**
 * Part the analysis proposes as bounded context of the application: a package directly below the base package, or
 * Maven modules that hold a subject.
 *
 * @param name    name of the bounded context
 * @param pattern package pattern relative to the base package, e.g. {@code lending..}; {@code null} for a part of
 *                modules
 * @param reason  why the part is proposed, in English
 * @param modules the Maven modules of the part, sorted; empty for a part of a package
 * @param common  {@code true} for a common part (shared kernel)
 */
public record PartitionProposal(String name, String pattern, String reason, List<String> modules, boolean common) {

    /**
     * Validates the components.
     *
     * @param name    not blank
     * @param pattern not blank, or {@code null} with modules
     * @param reason  not {@code null}
     * @param modules modules; {@code null} becomes empty
     * @param common  common part
     */
    public PartitionProposal {
        modules = modules == null ? List.of() : modules.stream().sorted().toList();
        if (name == null || name.isBlank() || (pattern == null || pattern.isBlank()) && modules.isEmpty()) {
            throw new IllegalArgumentException("a proposed bounded context needs a name and a pattern or modules");
        }
        Objects.requireNonNull(reason, "reason");
    }

    /**
     * Proposes a package as bounded context.
     *
     * @param name    not blank
     * @param pattern not blank
     * @param reason  not {@code null}
     */
    public PartitionProposal(final String name, final String pattern, final String reason) {
        this(name, pattern, reason, null, false);
    }
}
