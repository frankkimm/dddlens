package de.kimmlingen.dddlens.domain.diff;

import de.kimmlingen.dddlens.domain.export.ExportedFinding;
import java.util.Objects;

/**
 * Finding that exists only in one of two states.
 *
 * @param added   {@code true} if it is new, {@code false} if it was resolved
 * @param finding the finding as reported by the state it exists in
 */
public record FindingChange(boolean added, ExportedFinding finding) implements Comparable<FindingChange> {

    /**
     * Validates the components.
     *
     * @param added   direction of the change
     * @param finding not {@code null}
     */
    public FindingChange {
        Objects.requireNonNull(finding, "finding");
    }

    /**
     * Orders by the finding, resolved before new.
     *
     * @param other other change
     * @return the order
     */
    @Override
    public int compareTo(final FindingChange other) {
        final int byFinding = finding.compareTo(other.finding);
        return byFinding != 0 ? byFinding : Boolean.compare(added, other.added);
    }
}
