package de.kimmlingen.dddlens.application.comparison.model;

import java.util.Objects;

/**
 * Result of comparing two states of the code of an application.
 *
 * @param application name of the application
 * @param fromState   older state as given, e.g. {@code main}
 * @param toState     newer state as given; {@code null} for what the project directory has checked out
 * @param from        older state documented in its copy
 * @param to          newer state documented in its copy; {@code null} if both name the same commit
 * @param diff        the comparison; {@code null} if both name the same commit
 */
public record CodeStatesDiff(String application, String fromState, String toState,
        AnalysedState from, AnalysedState to, ModelDiffResult diff) {

    /**
     * Validates the components.
     *
     * @param application not {@code null}
     * @param fromState   not {@code null}
     * @param toState     state or {@code null}
     * @param from        not {@code null}
     * @param to          state or {@code null}
     * @param diff        comparison or {@code null}
     */
    public CodeStatesDiff {
        Objects.requireNonNull(application, "application");
        Objects.requireNonNull(fromState, "fromState");
        Objects.requireNonNull(from, "from");
    }

    /**
     * Whether both states name the same commit, so that there is nothing to compare.
     *
     * @return {@code true} without comparison
     */
    public boolean sameCommit() {
        return diff == null;
    }
}
