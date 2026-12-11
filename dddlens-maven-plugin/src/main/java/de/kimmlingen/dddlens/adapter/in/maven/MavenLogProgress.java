package de.kimmlingen.dddlens.adapter.in.maven;

import de.kimmlingen.dddlens.application.workspace.model.BuildRun;
import de.kimmlingen.dddlens.application.workspace.port.in.WorkspaceProgress;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.LongSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.maven.plugin.logging.Log;

/**
 * Shows the progress of a workspace run in the Maven log, with the same lines as the command line.
 */
class MavenLogProgress implements WorkspaceProgress {

    /** Interval of the sign of life during a build. */
    static final Duration HEARTBEAT = Duration.ofSeconds(30);

    /** Maven's line for the module it starts to build, e.g. {@code [INFO] Building order-domain 1.0 [3/9]}. */
    private static final Pattern MODULE = Pattern.compile("\\[INFO\\] Building (\\S+) \\S+\\s+\\[(\\d+/\\d+)\\]");

    private final Log log;

    private final Path workspaceDirectory;

    private final LongSupplier clock;

    private long stepStart;

    private long lastSign;

    private String module;

    /**
     * Creates the observer.
     *
     * @param log                the Maven log
     * @param workspaceDirectory folder of the workspace file; output directories are shown relative to it
     */
    MavenLogProgress(final Log log, final Path workspaceDirectory) {
        this(log, workspaceDirectory, System::nanoTime);
    }

    /**
     * Creates the observer with a given clock, e.g. in tests.
     *
     * @param log                the Maven log
     * @param workspaceDirectory folder of the workspace file
     * @param clock              current time in nanoseconds
     */
    MavenLogProgress(final Log log, final Path workspaceDirectory, final LongSupplier clock) {
        this.log = Objects.requireNonNull(log, "log");
        this.workspaceDirectory = Objects.requireNonNull(workspaceDirectory, "workspaceDirectory");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public void stepStarted(final String application, final Step step) {
        stepStart = clock.getAsLong();
        lastSign = stepStart;
        module = null;
        log.info(prefix(application) + switch (step) {
            case BUILD -> "building";
            case RESOLUTION -> "resolving artifacts";
            case ANALYSIS -> "analysing";
            case OUTPUT -> "writing outputs";
        } + " …");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public void buildActivity(final String application, final String line) {
        final Matcher matcher = MODULE.matcher(line);
        if (matcher.find()) {
            module = matcher.group(1) + " [" + matcher.group(2) + "]";
        }
        final long now = clock.getAsLong();
        if (now - lastSign >= HEARTBEAT.toNanos()) {
            lastSign = now;
            log.info(prefix(application) + "still building (" + duration(Duration.ofNanos(now - stepStart))
                + (module == null ? "" : ", " + module) + ")");
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public void buildOutputLine(final String application, final String line) {
        log.info(prefix(application) + line);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public void buildFinished(final String application, final BuildRun build) {
        final String duration = duration(build.duration());
        if (build.successful()) {
            log.info(prefix(application) + "build ok (" + duration + ")");
        } else if (build.timedOut()) {
            log.error(prefix(application) + "build stopped at its time limit (" + duration + ")");
        } else {
            log.error(prefix(application) + "build failed (exit " + build.exitCode() + ", " + duration + ")");
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public void applicationFinished(final ApplicationResult result) {
        if (result.failed()) {
            log.error(prefix(result.name()) + outcome(result));
            result.failure().logTail().forEach(line -> log.error("    " + line));
            if (!result.failure().logTail().isEmpty() && result.buildLog() != null) {
                log.error("    … (last " + result.failure().logTail().size() + " lines; complete: "
                    + relative(result.buildLog()) + ")");
            }
        } else if (result.warningCount() > 0) {
            log.warn(prefix(result.name()) + result.fileCount() + " files → " + folder(result.outputDirectory())
                + " (" + result.warningCount() + " warning(s))");
        } else {
            log.info(prefix(result.name()) + result.fileCount() + " files → " + folder(result.outputDirectory()));
        }
    }

    /**
     * Lines of the summary after all applications.
     *
     * @param result the result of the run
     * @return one line per application and the entry page
     */
    static List<String> summary(final WorkspaceResult result) {
        final int width = result.applications().stream().mapToInt(app -> app.name().length()).max().orElse(0);
        final List<String> lines = new ArrayList<>();
        lines.add("Summary");
        for (final ApplicationResult application : result.applications()) {
            lines.add("  " + application.name() + " ".repeat(width - application.name().length()) + "  "
                + outcome(application));
        }
        if (result.system() != null) {
            lines.add("  (system)" + " ".repeat(Math.max(0, width - "(system)".length())) + "  "
                + result.system().describe());
        }
        if (result.index() != null) {
            lines.add("Entry page: " + result.index());
        }
        return lines;
    }

    private static String outcome(final ApplicationResult result) {
        return switch (result.outcome()) {
            case SUCCESSFUL -> "successful";
            case WITH_FINDINGS -> "with findings – " + result.warningCount() + " warning(s)";
            case FAILED -> "failed – " + result.failure().stage().name().toLowerCase(Locale.ROOT) + ": "
                + result.failure().message();
        };
    }

    private static String prefix(final String application) {
        return "[" + application + "] ";
    }

    private static String duration(final Duration duration) {
        final long seconds = Math.round(duration.toMillis() / 1000.0);
        return seconds / 60 + "m" + String.format(Locale.ROOT, "%02d", seconds % 60) + "s";
    }

    private String folder(final Path directory) {
        final String path = relative(directory);
        return path.isEmpty() ? "." : path + "/";
    }

    private String relative(final Path file) {
        try {
            return workspaceDirectory.relativize(file).toString().replace('\\', '/');
        } catch (final IllegalArgumentException e) {
            return file.toString();
        }
    }
}
