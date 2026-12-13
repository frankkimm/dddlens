package de.kimmlingen.dddlens.worker.application.port.out;

import de.kimmlingen.dddlens.worker.application.model.AnalysisOutcome;
import de.kimmlingen.dddlens.worker.application.model.RecordedState;
import de.kimmlingen.dddlens.worker.application.model.WorkspaceState;
import de.kimmlingen.dddlens.worker.domain.StateComparison;

/**
 * What the steps of the process ask of dddlens: each method is one use case of the web UI, called synchronously.
 */
public interface DddlensPort {

    /**
     * The workspace the web UI has open, with its applications.
     *
     * @return the workspace
     */
    WorkspaceState workspace();

    /**
     * Renders the charts of an application in an environment, sub-charts included, and counts the resources.
     *
     * @param environment the environment
     * @param application the application
     * @return number of resources of the tree
     */
    int deploymentResources(String environment, String application);

    /**
     * Analyses one application without build.
     *
     * @param application the application
     * @return how the analysis ended
     */
    AnalysisOutcome analyse(String application);

    /**
     * Compares a recorded state with what the project directories have now.
     *
     * @param from the recorded state, a commit
     * @return the differences
     */
    StateComparison compareWithWorking(String from);

    /**
     * Starts a full run that renders the diagrams and pages of all applications from the classes as they are.
     *
     * @return identifier of the run
     */
    String render();

    /**
     * Records the outputs as one commit, the state the published pages show.
     *
     * @param message message of the commit
     * @return the commit or why there is none
     */
    RecordedState record(String message);

    /**
     * The last lines of the log of the web UI server.
     *
     * @return the lines
     */
    String serverLog();
}
