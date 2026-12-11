package de.kimmlingen.dddlens.application.testsupport;

import de.kimmlingen.dddlens.application.analysis.model.AnalysisOutcome;
import de.kimmlingen.dddlens.application.analysis.port.out.AnalysisReportPort;
import de.kimmlingen.dddlens.domain.output.Document;

/**
 * Report of an analysis with a fixed file name and text, and a page that only wraps the text.
 */
public final class FixedAnalysisReport implements AnalysisReportPort {

    private final String fileName;

    /**
     * Creates the report.
     *
     * @param fileName file name of the report
     */
    public FixedAnalysisReport(final String fileName) {
        this.fileName = fileName;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Document report(final AnalysisOutcome outcome) {
        return new Document(fileName, "report");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Document page(final Document report, final String language) {
        return new Document(PAGE, "<p>" + report.content() + "</p>");
    }
}
