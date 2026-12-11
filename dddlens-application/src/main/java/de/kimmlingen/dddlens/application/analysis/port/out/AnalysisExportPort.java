package de.kimmlingen.dddlens.application.analysis.port.out;

import de.kimmlingen.dddlens.application.analysis.model.AnalysisOutcome;
import de.kimmlingen.dddlens.domain.output.Document;

/**
 * Exports the result of an analysis in a machine-readable form ({@code analysis.json}), independent of the language.
 */
public interface AnalysisExportPort {

    /** File name of the export. */
    String FILE = "analysis.json";

    /**
     * Exports the result.
     *
     * @param outcome the result of the analysis
     * @return the export
     */
    Document export(AnalysisOutcome outcome);
}
