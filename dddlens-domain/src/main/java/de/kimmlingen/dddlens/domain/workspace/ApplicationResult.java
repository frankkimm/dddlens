package de.kimmlingen.dddlens.domain.workspace;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;

/**
 * Result of documenting one application in a workspace run.
 *
 * @param name            name of the application
 * @param outputDirectory output directory
 * @param failure         why it failed; {@code null} if it did not
 * @param index           diagram page of the application; {@code null} if none was written
 * @param report          assignment report; {@code null} if none was written
 * @param buildLog        log file of the build; {@code null} without build
 * @param buildDuration   duration of the build; {@code null} without build
 * @param fileCount       number of written files
 * @param errorCount      number of error findings
 * @param warningCount    number of warnings
 * @param images          page with the images of the diagrams; {@code null} if none was written
 * @param fromSources     {@code true} if the sources were compiled and analysed instead of compiled classes
 */
public record ApplicationResult(String name, Path outputDirectory, ApplicationFailure failure, Path index,
        Path report, Path buildLog, Duration buildDuration, int fileCount, long errorCount, long warningCount,
        Path images, boolean fromSources) {

    /**
     * Creates a result read from compiled classes.
     *
     * @param name            name; must not be {@code null}
     * @param outputDirectory output directory; must not be {@code null}
     * @param failure         failure or {@code null}
     * @param index           diagram page or {@code null}
     * @param report          report or {@code null}
     * @param buildLog        build log or {@code null}
     * @param buildDuration   build duration or {@code null}
     * @param fileCount       written files, not negative
     * @param errorCount      error findings, not negative
     * @param warningCount    warnings, not negative
     * @param images          page with the images or {@code null}
     */
    public ApplicationResult(final String name, final Path outputDirectory, final ApplicationFailure failure,
            final Path index, final Path report, final Path buildLog, final Duration buildDuration,
            final int fileCount, final long errorCount, final long warningCount, final Path images) {
        this(name, outputDirectory, failure, index, report, buildLog, buildDuration, fileCount, errorCount,
            warningCount, images, false);
    }

    /**
     * Validates the components.
     *
     * @param name            name; must not be {@code null}
     * @param outputDirectory output directory; must not be {@code null}
     * @param failure         failure or {@code null}
     * @param index           diagram page or {@code null}
     * @param report          report or {@code null}
     * @param buildLog        build log or {@code null}
     * @param buildDuration   build duration or {@code null}
     * @param fileCount       written files, not negative
     * @param errorCount      error findings, not negative
     * @param warningCount    warnings, not negative
     * @param images          page with the images or {@code null}
     * @param fromSources     whether the sources were analysed
     */
    public ApplicationResult {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(outputDirectory, "outputDirectory");
        if (fileCount < 0 || errorCount < 0 || warningCount < 0) {
            throw new IllegalArgumentException("counts must not be negative");
        }
    }

    /**
     * Creates a result without a page of images.
     *
     * @param name            name; must not be {@code null}
     * @param outputDirectory output directory; must not be {@code null}
     * @param failure         failure or {@code null}
     * @param index           diagram page or {@code null}
     * @param report          report or {@code null}
     * @param buildLog        build log or {@code null}
     * @param buildDuration   build duration or {@code null}
     * @param fileCount       written files, not negative
     * @param errorCount      error findings, not negative
     * @param warningCount    warnings, not negative
     */
    public ApplicationResult(final String name, final Path outputDirectory, final ApplicationFailure failure,
            final Path index, final Path report, final Path buildLog, final Duration buildDuration,
            final int fileCount, final long errorCount, final long warningCount) {
        this(name, outputDirectory, failure, index, report, buildLog, buildDuration, fileCount, errorCount,
            warningCount, null);
    }

    /**
     * Outcome derived from failure and findings.
     *
     * @return {@link ApplicationOutcome#FAILED} with a failure, {@link ApplicationOutcome#WITH_FINDINGS} with
     *     warnings, otherwise {@link ApplicationOutcome#SUCCESSFUL}
     */
    public ApplicationOutcome outcome() {
        if (failure != null) {
            return ApplicationOutcome.FAILED;
        }
        return warningCount > 0 ? ApplicationOutcome.WITH_FINDINGS : ApplicationOutcome.SUCCESSFUL;
    }

    /**
     * Whether the application failed.
     *
     * @return {@code true} if it failed
     */
    public boolean failed() {
        return failure != null;
    }
}
