package de.kimmlingen.dddlens.application.workspace.port.in;

import de.kimmlingen.dddlens.application.workspace.model.BuildRun;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.SystemResult;

/**
 * Observer of a workspace run, implemented by the accesses to show progress while the run is going on. All methods
 * do nothing by default.
 */
public interface WorkspaceProgress {

    /** Observer that ignores everything. */
    WorkspaceProgress NONE = new WorkspaceProgress() {
    };

    /**
     * An application is about to be documented.
     *
     * @param application name of the application
     */
    default void applicationStarted(final String application) {
    }

    /**
     * A step of an application begins.
     *
     * @param application name of the application
     * @param step        the step
     */
    default void stepStarted(final String application, final Step step) {
    }

    /**
     * How far a step of an application is, where it goes through a known number of items: the classes read in the
     * analysis, the source files compiled in the resolution, the images rendered in the output. Called often; an
     * observer that passes it on should thin it out.
     *
     * @param application name of the application
     * @param step        the step
     * @param done        number of items done
     * @param total       number of all items
     * @param item        the item being worked on now; {@code null} when done or unknown
     */
    default void stepProgress(final String application, final Step step, final int done, final int total,
            final String item) {
    }

    /**
     * A line of build output, passed on always, so that an observer can show what the build is doing.
     *
     * @param application name of the application
     * @param line        the line
     */
    default void buildActivity(final String application, final String line) {
    }

    /**
     * A line of build output, only passed on with verbose output.
     *
     * @param application name of the application
     * @param line        the line
     */
    default void buildOutputLine(final String application, final String line) {
    }

    /**
     * The build of an application ended.
     *
     * @param application name of the application
     * @param build       outcome of the build
     */
    default void buildFinished(final String application, final BuildRun build) {
    }

    /**
     * An application is done.
     *
     * @param result its result
     */
    default void applicationFinished(final ApplicationResult result) {
    }

    /**
     * An application not selected for the run is read without build and without outputs, so that the use cases of
     * the selected ones continue into it.
     *
     * @param application its name
     */
    default void contextStarted(final String application) {
    }

    /**
     * An application not selected for the run has been read for the continuations, or could not be.
     *
     * @param application its name
     * @param read        {@code true} if its model could be built; otherwise nothing continues into it
     */
    default void contextFinished(final String application, final boolean read) {
    }

    /**
     * Reading, fetching and rendering the deliveries of the workspace begins.
     */
    default void deliveriesStarted() {
    }

    /**
     * Tells how far reading the deliveries is.
     *
     * @param done  number of deliveries done
     * @param total number of all deliveries
     * @param item  the delivery being rendered now; {@code null} when done
     */
    default void deliveriesProgress(final int done, final int total, final String item) {
    }

    /**
     * The deliveries of the workspace are read.
     *
     * @param deliveries number of deliveries read
     * @param rendered   number of them rendered
     */
    default void deliveriesFinished(final int deliveries, final int rendered) {
    }

    /**
     * The system overview is done or was skipped, because the run covered selected applications only.
     *
     * @param result its result
     */
    default void systemFinished(final SystemResult result) {
    }

    /**
     * Steps of documenting an application, in the order they run.
     */
    enum Step {
        /** Running the build command. */
        BUILD,
        /** Resolving the artifacts. */
        RESOLUTION,
        /** Reading the classes and building the architecture model. */
        ANALYSIS,
        /** Rendering diagrams and report and writing the files. */
        OUTPUT
    }
}
