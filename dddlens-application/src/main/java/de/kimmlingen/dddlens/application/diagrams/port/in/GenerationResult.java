package de.kimmlingen.dddlens.application.diagrams.port.in;

import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.Severity;
import java.nio.file.Path;
import java.util.List;

/**
 * Output of {@link GenerateDiagramsUseCase}.
 *
 * @param files    written files, sorted
 * @param findings all findings of model building and rendering, sorted
 * @param report   path of the assignment report
 */
public record GenerationResult(List<Path> files, List<Finding> findings, Path report) {

    /**
     * Copies the lists.
     *
     * @param files    files; {@code null} becomes empty
     * @param findings findings; {@code null} becomes empty
     * @param report   report path
     */
    public GenerationResult {
        files = files == null ? List.of() : List.copyOf(files);
        findings = findings == null ? List.of() : List.copyOf(findings);
    }

    /**
     * Number of findings with severity {@link Severity#ERROR}.
     *
     * @return the number of errors
     */
    public long errorCount() {
        return findings.stream().filter(finding -> finding.severity() == Severity.ERROR).count();
    }

    /**
     * Tells whether the run succeeded.
     *
     * @return {@code true} if there are no errors
     */
    public boolean successful() {
        return errorCount() == 0;
    }
}
