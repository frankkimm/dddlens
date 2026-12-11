package de.kimmlingen.dddlens.application.comparison.port.out;

import de.kimmlingen.dddlens.application.comparison.model.WorkspaceDiff;
import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import de.kimmlingen.dddlens.domain.diff.ModelDiff;
import de.kimmlingen.dddlens.domain.output.Document;
import java.util.Map;

/**
 * Writes the machine-readable, versioned result of a comparison, complete and independent of the language.
 */
public interface DiffExportPort {

    /**
     * Exports the comparison of two exports of an application.
     *
     * @param diff   the comparison
     * @param failed met conditions with the number of changes meeting them
     * @return the result
     */
    Document export(ModelDiff diff, Map<DiffCondition, Integer> failed);

    /**
     * Exports the comparison of two states of a workspace.
     *
     * @param diff   the comparison; report and export are not set yet
     * @param failed met conditions with the number of changes meeting them
     * @return the result
     */
    Document export(WorkspaceDiff diff, Map<DiffCondition, Integer> failed);
}
