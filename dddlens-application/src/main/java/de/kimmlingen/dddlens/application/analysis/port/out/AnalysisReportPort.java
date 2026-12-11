package de.kimmlingen.dddlens.application.analysis.port.out;

import de.kimmlingen.dddlens.application.analysis.model.AnalysisOutcome;
import de.kimmlingen.dddlens.domain.output.Document;

/**
 * Renders the report of an analysis, which justifies every proposed rule ({@code analysis-report.md}).
 */
public interface AnalysisReportPort {

    /** File name of the report. */
    String FILE = "analysis-report.md";

    /** File name of the page of the report for the browser. */
    String PAGE = "analysis-report.html";

    /**
     * Renders the report in the language of the options.
     *
     * @param outcome the result of the analysis
     * @return the report
     */
    Document report(AnalysisOutcome outcome);

    /**
     * Renders the page of a report for the browser ({@code analysis-report.html}), with a link back to the overview
     * of the application.
     *
     * @param report   the report
     * @param language language of the page
     * @return the page
     */
    Document page(Document report, String language);
}
