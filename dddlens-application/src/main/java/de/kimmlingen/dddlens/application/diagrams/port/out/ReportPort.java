package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.output.Document;

/**
 * Renders the assignment report: role and source of every type and the findings, for human readers.
 */
public interface ReportPort {

    /**
     * Renders the report.
     *
     * @param model       the model including all findings of the run
     * @param environment rendering environment (language, file names)
     * @return the report with its file name
     */
    Document report(ArchitectureModel model, RenderingEnvironment environment);
}
