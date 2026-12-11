package de.kimmlingen.dddlens.application.comparison.port.in;

import de.kimmlingen.dddlens.application.comparison.model.ModelDiffResult;
import de.kimmlingen.dddlens.application.error.DddlensException;

/**
 * Compares two model exports of an application and reports what changed in its architecture.
 */
public interface CompareModelsUseCase {

    /**
     * Compares the exports, writes report and result as requested and checks the conditions.
     *
     * @param command the two states, conditions and output
     * @return changes, report, result, written files and met conditions
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} if an export is missing or invalid
     */
    ModelDiffResult execute(CompareModelsCommand command);
}
