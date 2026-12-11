package de.kimmlingen.dddlens.application.comparison.model;

import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import de.kimmlingen.dddlens.domain.diff.ModelDiff;
import de.kimmlingen.dddlens.domain.output.Document;
import java.nio.file.Path;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Result of comparing two model exports.
 *
 * @param diff          the changes
 * @param report        the report for people
 * @param export        the machine-readable result
 * @param writtenFiles  written files; empty if nothing was written
 * @param metConditions met conditions with the number of changes meeting them, in the order of the conditions
 */
public record ModelDiffResult(ModelDiff diff, Document report, Document export, List<Path> writtenFiles,
        Map<DiffCondition, Integer> metConditions) {

    /**
     * Validates and normalises the components.
     *
     * @param diff          not {@code null}
     * @param report        not {@code null}
     * @param export        not {@code null}
     * @param writtenFiles  files; {@code null} becomes empty
     * @param metConditions conditions; {@code null} becomes empty
     */
    public ModelDiffResult {
        Objects.requireNonNull(diff, "diff");
        Objects.requireNonNull(report, "report");
        Objects.requireNonNull(export, "export");
        writtenFiles = writtenFiles == null ? List.of() : List.copyOf(writtenFiles);
        metConditions = conditions(metConditions);
    }

    /**
     * Tells whether a condition is met.
     *
     * @return {@code true} if at least one condition is met
     */
    public boolean failed() {
        return !metConditions.isEmpty();
    }

    /**
     * Copies met conditions into an unmodifiable map in the order of the conditions.
     *
     * @param conditions conditions or {@code null}
     * @return the copy
     */
    static Map<DiffCondition, Integer> conditions(final Map<DiffCondition, Integer> conditions) {
        final Map<DiffCondition, Integer> copy = new EnumMap<>(DiffCondition.class);
        if (conditions != null) {
            copy.putAll(conditions);
        }
        return Collections.unmodifiableMap(copy);
    }
}
