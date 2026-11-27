package de.kimmlingen.dddlens.application.port.in;

import de.kimmlingen.dddlens.domain.workspace.ApplicationFailure;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Result of the analysis of a workspace.
 *
 * @param workspaceFile the workspace file
 * @param applications  the result of each application, in the order of the workspace file
 */
public record WorkspaceAnalysisResult(Path workspaceFile, List<ApplicationAnalysis> applications) {

    /**
     * Copies the list.
     *
     * @param workspaceFile not {@code null}
     * @param applications  {@code null} becomes empty
     */
    public WorkspaceAnalysisResult {
        Objects.requireNonNull(workspaceFile, "workspaceFile");
        applications = applications == null ? List.of() : List.copyOf(applications);
    }

    /**
     * Tells whether an application failed for another reason than its input.
     *
     * @return {@code true} with such a failure
     */
    public boolean failed() {
        return applications.stream().anyMatch(application -> application.failure() != null
            && !application.invalidInput());
    }

    /**
     * Tells whether an application could not be analysed because of its input, e.g. a base package that cannot be
     * determined.
     *
     * @return {@code true} with such a failure
     */
    public boolean invalidInput() {
        return applications.stream().anyMatch(ApplicationAnalysis::invalidInput);
    }

    /**
     * Tells whether an application got a partial proposal.
     *
     * @return {@code true} with a partial proposal
     */
    public boolean partial() {
        return applications.stream().anyMatch(application -> application.result() != null
            && application.result().partial());
    }

    /**
     * Result of one application: either the analysis or the failure.
     *
     * @param name         name of the application
     * @param output       output directory of the application
     * @param result       the analysis, {@code null} after a failure
     * @param failure      the failure, {@code null} after an analysis
     * @param invalidInput {@code true} if the failure lies in the input of the analysis
     */
    public record ApplicationAnalysis(String name, Path output, AnalysisResult result, ApplicationFailure failure,
            boolean invalidInput) {

        /**
         * Checks that there is either a result or a failure.
         *
         * @param name         not {@code null}
         * @param output       any
         * @param result       result or {@code null}
         * @param failure      failure or {@code null}
         * @param invalidInput only with a failure
         */
        public ApplicationAnalysis {
            Objects.requireNonNull(name, "name");
            if ((result == null) == (failure == null) || invalidInput && failure == null) {
                throw new IllegalArgumentException("either result or failure: " + name);
            }
        }
    }
}
