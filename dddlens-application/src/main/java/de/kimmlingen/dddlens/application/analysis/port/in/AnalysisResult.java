package de.kimmlingen.dddlens.application.analysis.port.in;

import de.kimmlingen.dddlens.domain.analysis.AnalysisStatus;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Result of the analysis of one application.
 *
 * @param status               complete or partial
 * @param selectedProfile      name of the profile the proposal follows
 * @param score                score of that profile
 * @param configurationWritten the configuration written, {@code null} if an existing one was kept
 * @param proposalFile         the proposal written next to the report, {@code null} if the configuration was written
 * @param report               the report
 * @param export               the machine-readable result
 * @param agreement            agreement with the existing configuration, {@code null} without comparison
 * @param deviations           number of types with other roles than in the existing configuration
 * @param typesInScope         types in the proposed scope
 * @param typesWithRole        of them with a role
 * @param openTypes            of them without a role
 * @param existingProblem      why the existing configuration could not be compared, {@code null} if it could
 */
public record AnalysisResult(AnalysisStatus status, String selectedProfile, double score, Path configurationWritten,
        Path proposalFile, Path report, Path export, Double agreement, int deviations, int typesInScope,
        int typesWithRole, int openTypes, String existingProblem) {

    /**
     * Validates the result.
     *
     * @param status               not {@code null}
     * @param selectedProfile      not {@code null}
     * @param score                any
     * @param configurationWritten any
     * @param proposalFile         any
     * @param report               any
     * @param export               any
     * @param agreement            any
     * @param deviations           any
     * @param typesInScope         any
     * @param typesWithRole        any
     * @param openTypes            any
     * @param existingProblem      any
     */
    public AnalysisResult {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(selectedProfile, "selectedProfile");
    }

    /**
     * Tells whether the proposal is partial.
     *
     * @return {@code true} for a partial proposal
     */
    public boolean partial() {
        return status == AnalysisStatus.PARTIAL;
    }
}
