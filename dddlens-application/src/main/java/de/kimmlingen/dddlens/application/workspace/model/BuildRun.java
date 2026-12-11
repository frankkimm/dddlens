package de.kimmlingen.dddlens.application.workspace.model;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * Outcome of a build command.
 *
 * @param exitCode exit code of the command; {@code -1} if it was stopped at its time limit
 * @param timedOut {@code true} if the command exceeded its time limit and was stopped
 * @param duration how long the command ran
 * @param log      log file with the complete output
 * @param tail     last lines of the output
 */
public record BuildRun(int exitCode, boolean timedOut, Duration duration, Path log, List<String> tail) {

    /** Number of lines kept as tail. */
    public static final int TAIL_LINES = 20;

    /**
     * Validates the components and copies the lines.
     *
     * @param exitCode exit code
     * @param timedOut whether the time limit was exceeded
     * @param duration duration; must not be {@code null}
     * @param log      log file; must not be {@code null}
     * @param tail     lines or {@code null}
     */
    public BuildRun {
        Objects.requireNonNull(duration, "duration");
        Objects.requireNonNull(log, "log");
        tail = tail == null ? List.of() : List.copyOf(tail);
    }

    /**
     * Whether the build succeeded.
     *
     * @return {@code true} if it ended in time with exit code 0
     */
    public boolean successful() {
        return !timedOut && exitCode == 0;
    }
}
