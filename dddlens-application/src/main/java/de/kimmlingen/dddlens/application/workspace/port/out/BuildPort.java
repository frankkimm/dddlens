package de.kimmlingen.dddlens.application.workspace.port.out;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.BuildRun;
import de.kimmlingen.dddlens.domain.workspace.Build;
import java.nio.file.Path;
import java.time.Duration;
import java.util.function.Consumer;

/**
 * Runs the build of an application before its analysis.
 */
public interface BuildPort {

    /**
     * Runs the build command in the project directory and waits for it, at most for the time limit. The complete
     * output goes to the log file; every line is also passed to the consumer.
     *
     * @param build   project directory and command
     * @param timeout time limit
     * @param log     log file to write
     * @param lines   receives every output line
     * @return exit code, duration, log file and last lines; a failing command is a result, not an exception
     * @throws DddlensException with {@link DddlensException#BUILD_FAILED} if the command cannot be started, e.g.
     *     because the project directory does not exist
     */
    BuildRun run(Build build, Duration timeout, Path log, Consumer<String> lines);
}
