package de.kimmlingen.dddlens.application.diagrams.model;

import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Files written for one model, the findings of the model and the assignment report.
 *
 * @param files    written files
 * @param findings all findings of the model, including those raised while rendering
 * @param report   the assignment report
 * @param images   page with the images of the diagrams; {@code null} if none was written
 * @param useCaseViews views of the use cases of the run, for their continuation in a workspace
 * @param diagrams     the diagrams of the run, for the documentation pages
 * @param texts        the texts of the diagrams of the run, for the diagram page of the application
 */
public record GeneratedOutput(List<Path> files, List<Finding> findings, Path report, Path images,
        List<UseCaseView> useCaseViews, List<DiagramSpec> diagrams, List<DiagramText> texts) {

    /**
     * Copies the lists; {@code null} becomes empty.
     *
     * @param files    written files
     * @param findings findings
     * @param report   the assignment report
     * @param images   page with the images or {@code null}
     * @param useCaseViews views or {@code null}
     * @param diagrams     diagrams or {@code null}
     * @param texts        texts or {@code null}
     */
    public GeneratedOutput {
        files = files == null ? List.of() : List.copyOf(files);
        findings = findings == null ? List.of() : List.copyOf(findings);
        Objects.requireNonNull(report, "report");
        useCaseViews = useCaseViews == null ? List.of() : List.copyOf(useCaseViews);
        diagrams = diagrams == null ? List.of() : List.copyOf(diagrams);
        texts = texts == null ? List.of() : List.copyOf(texts);
    }

    /**
     * Creates the output without the texts of the diagrams.
     *
     * @param files        written files
     * @param findings     findings
     * @param report       the assignment report
     * @param images       page with the images or {@code null}
     * @param useCaseViews views or {@code null}
     * @param diagrams     diagrams or {@code null}
     */
    public GeneratedOutput(final List<Path> files, final List<Finding> findings, final Path report,
            final Path images, final List<UseCaseView> useCaseViews, final List<DiagramSpec> diagrams) {
        this(files, findings, report, images, useCaseViews, diagrams, null);
    }

    /**
     * Creates the output without the diagrams.
     *
     * @param files        written files
     * @param findings     findings
     * @param report       the assignment report
     * @param images       page with the images or {@code null}
     * @param useCaseViews views or {@code null}
     */
    public GeneratedOutput(final List<Path> files, final List<Finding> findings, final Path report,
            final Path images, final List<UseCaseView> useCaseViews) {
        this(files, findings, report, images, useCaseViews, null);
    }

    /**
     * Creates the output without views of the use cases.
     *
     * @param files    written files
     * @param findings findings
     * @param report   the assignment report
     * @param images   page with the images or {@code null}
     */
    public GeneratedOutput(final List<Path> files, final List<Finding> findings, final Path report,
            final Path images) {
        this(files, findings, report, images, null, null);
    }

    /**
     * Creates the output without a page of images.
     *
     * @param files    written files
     * @param findings findings
     * @param report   the assignment report
     */
    public GeneratedOutput(final List<Path> files, final List<Finding> findings, final Path report) {
        this(files, findings, report, null);
    }

    /**
     * Number of error findings.
     *
     * @return number of findings with severity {@link Severity#ERROR}
     */
    public long errorCount() {
        return count(Severity.ERROR);
    }

    /**
     * Number of warnings.
     *
     * @return number of findings with severity {@link Severity#WARNING}
     */
    public long warningCount() {
        return count(Severity.WARNING);
    }

    /**
     * Whether the model is free of error findings.
     *
     * @return {@code true} without error findings
     */
    public boolean successful() {
        return errorCount() == 0;
    }

    private long count(final Severity severity) {
        return findings.stream().filter(finding -> finding.severity() == severity).count();
    }
}
