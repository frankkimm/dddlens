package de.kimmlingen.dddlens.application.analysis.port.in;

import de.kimmlingen.dddlens.application.workspace.port.in.WorkspaceProgress;
import de.kimmlingen.dddlens.domain.workspace.ApplicationFailure;

/**
 * Receives the progress of an analysis of a workspace: the steps of build and resolution like a workspace run, then
 * the result or failure of each application.
 */
public interface AnalysisProgress extends WorkspaceProgress {

    /** Receiver that ignores everything. */
    AnalysisProgress NONE = new AnalysisProgress() {
    };

    /**
     * An application was analysed.
     *
     * @param application name of the application
     * @param result      the result
     */
    default void applicationAnalysed(final String application, final AnalysisResult result) {
    }

    /**
     * The analysis of an application failed; the other applications go on.
     *
     * @param application name of the application
     * @param failure     the failure
     */
    default void applicationFailed(final String application, final ApplicationFailure failure) {
    }
}
