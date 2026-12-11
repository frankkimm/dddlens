package de.kimmlingen.dddlens.application.correction.port.in;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;

/**
 * Runs one application of a workspace quickly after a correction: without build, images, sequence diagrams and
 * documentation pages, into a folder for temporary files, so that the views show the effect within seconds.
 */
public interface QuickRunUseCase {

    /**
     * Runs the application.
     *
     * @param command workspace and application
     * @return how the run ended
     */
    Result execute(Command command);

    /**
     * What to run.
     *
     * @param workspaceFile the workspace file
     * @param application   name of the application
     */
    record Command(Path workspaceFile, String application) {

        /**
         * Checks the values.
         *
         * @param workspaceFile not {@code null}
         * @param application   not {@code null}
         */
        public Command {
            Objects.requireNonNull(workspaceFile, "workspaceFile");
            Objects.requireNonNull(application, "application");
        }
    }

    /**
     * How a quick run ended.
     *
     * @param application name of the application
     * @param successful  {@code true} if the outputs were written
     * @param stage       stage of a failure, e.g. {@code CONFIGURATION}; {@code null} if successful
     * @param message     cause of a failure; {@code null} if successful
     * @param errors      error findings
     * @param warnings    warning findings
     * @param duration    how long it took
     */
    record Result(String application, boolean successful, String stage, String message, int errors, int warnings,
            Duration duration) {
    }
}
