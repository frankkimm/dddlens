package de.kimmlingen.dddlens.application.comparison.port.in;

import de.kimmlingen.dddlens.application.comparison.model.CodeStatesDiff;

/**
 * Compares two states of the code of an application: both are documented in copies of their own and their exports
 * compared as by the architecture diff.
 */
public interface CompareCodeStatesUseCase {

    /**
     * Compares two states.
     *
     * @param command application, states and options
     * @return both states and the comparison
     */
    CodeStatesDiff execute(CompareCodeStatesCommand command);
}
