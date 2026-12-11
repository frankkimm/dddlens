package de.kimmlingen.dddlens.application.analysis.port.in;

/**
 * Proposes the configurations of the applications of a workspace: builds and resolves each application like a
 * workspace run and analyses it. A missing configuration is no error, it is what the analysis writes; the failure of
 * one application does not stop the others.
 */
public interface AnalyzeWorkspaceUseCase {

    /**
     * Analyses the applications.
     *
     * @param command workspace file, selection and options
     * @return the result of each application
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_WORKSPACE} for an invalid workspace
     *     or an unknown application, with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_INPUT} for an unknown profile or a
     *     base package given for more than one application
     */
    WorkspaceAnalysisResult execute(AnalyzeWorkspaceCommand command);
}
