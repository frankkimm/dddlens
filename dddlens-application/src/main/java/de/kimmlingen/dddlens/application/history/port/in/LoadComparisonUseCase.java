package de.kimmlingen.dddlens.application.history.port.in;

import de.kimmlingen.dddlens.application.exploration.model.view.View;

/**
 * Compares two states of the workspace.
 */
public interface LoadComparisonUseCase {

    /**
     * Compares two states.
     *
     * @param from        the older state: a commit or {@code WORKING}
     * @param to          the newer state
     * @return the elements that are new, removed or changed
     */
    View.Comparison execute(String from, String to);
}
