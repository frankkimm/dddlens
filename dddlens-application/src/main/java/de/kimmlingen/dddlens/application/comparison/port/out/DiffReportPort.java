package de.kimmlingen.dddlens.application.comparison.port.out;

import de.kimmlingen.dddlens.application.comparison.model.DiffOutput;
import de.kimmlingen.dddlens.application.comparison.model.WorkspaceDiff;
import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import de.kimmlingen.dddlens.domain.diff.ModelDiff;
import de.kimmlingen.dddlens.domain.output.Document;
import java.util.Map;

/**
 * Writes the report of a comparison for people, e.g. as comment of a pull request.
 */
public interface DiffReportPort {

    /**
     * Writes the report of the comparison of two exports of an application.
     *
     * @param diff      the comparison
     * @param output    language and maximum length
     * @param failed    met conditions with the number of changes meeting them, in the order of the conditions
     * @return the report
     */
    Document render(ModelDiff diff, DiffOutput output, Map<DiffCondition, Integer> failed);

    /**
     * Writes the report of the comparison of two states of a workspace.
     *
     * @param diff   the comparison; report and export are not set yet
     * @param output language and maximum length
     * @param failed met conditions with the number of changes meeting them
     * @return the report
     */
    Document render(WorkspaceDiff diff, DiffOutput output, Map<DiffCondition, Integer> failed);
}
