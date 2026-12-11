package de.kimmlingen.dddlens.application.comparison.model;

import de.kimmlingen.dddlens.domain.diff.ModelDiff;
import java.util.Objects;

/**
 * Comparison of one application of a workspace between two states.
 *
 * @param name   name of the application
 * @param state  whether it was compared or exists in one state only
 * @param reason why it could not be compared; only with {@link State#NOT_COMPARABLE}
 * @param diff   the changes; only with {@link State#COMPARED}
 */
public record ApplicationDiff(String name, State state, String reason, ModelDiff diff) {

    /** Reason: the older state has no model export of the application. */
    public static final String MISSING_IN_FROM = "missing-in-from";

    /** Reason: the newer state has no model export of the application. */
    public static final String MISSING_IN_TO = "missing-in-to";

    /** Reason: neither state has a model export of the application. */
    public static final String MISSING_IN_BOTH = "missing-in-both";

    /** Reason: the output directory of the application lies outside the repository. */
    public static final String OUTSIDE_REPOSITORY = "outside-repository";

    /**
     * State of the comparison of an application.
     */
    public enum State {

        /** Both states have an export; the changes are in the diff. */
        COMPARED,

        /** Only the newer state has the application. */
        ADDED,

        /** Only the older state has the application. */
        REMOVED,

        /** The application exists in both states, but an export is missing. */
        NOT_COMPARABLE
    }

    /**
     * Validates the components.
     *
     * @param name   not {@code null}
     * @param state  not {@code null}
     * @param reason required exactly for a not comparable application
     * @param diff   required exactly for a compared application
     */
    public ApplicationDiff {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(state, "state");
        if (state == State.COMPARED != (diff != null)) {
            throw new IllegalArgumentException("a diff belongs to a compared application only: " + name);
        }
        if (state == State.NOT_COMPARABLE != (reason != null)) {
            throw new IllegalArgumentException("a reason belongs to a not comparable application only: " + name);
        }
    }

    /**
     * Tells whether anything changed for the application.
     *
     * @return {@code false} only for a compared application without change
     */
    public boolean changed() {
        return state != State.COMPARED || !diff.empty();
    }
}
