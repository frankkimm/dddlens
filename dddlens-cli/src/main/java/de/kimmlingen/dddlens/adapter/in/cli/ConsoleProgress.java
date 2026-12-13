package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.analysis.port.in.AnalysisProgress;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalysisResult;
import de.kimmlingen.dddlens.application.workspace.model.BuildRun;
import de.kimmlingen.dddlens.domain.workspace.ApplicationFailure;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.SystemResult;
import java.io.Console;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shows the progress of a workspace run on the console, every line prefixed with the name of the application.
 * Finished builds and applications stay as lines. On a terminal a status line below them shows the running step, the
 * elapsed time, how many items of the step are done (source files compiled, classes read, images rendered) and,
 * during a Maven build, the module being built; it is overwritten in place and redrawn every second, so that the time
 * runs on during long steps. Without a terminal (redirected output, CI) there are no control characters: one line per
 * step and, during long builds, a sign of life every 30 seconds. For an analysis it names profile, coverage,
 * agreement and the files written. Only ASCII is written, so that every console code page shows it.
 */
public class ConsoleProgress implements AnalysisProgress {

    /** Activity of an application not selected for the run, read only for the use case continuations. */
    static final String CONTEXT = "reading for use case continuations";

    /** Activity of reading, fetching and rendering the deliveries of the workspace. */
    static final String DELIVERIES = "reading deliveries";

    /** Name shown for work of the whole workspace. */
    static final String SYSTEM = "system";

    /** Interval of the sign of life during a build without a terminal. */
    static final Duration HEARTBEAT = Duration.ofSeconds(30);

    /** Shortest interval between two redraws of the status line for the progress of a step. */
    static final Duration REDRAW = Duration.ofMillis(200);

    /** Interval at which the status line is redrawn on a terminal while a step runs, so that the time runs on. */
    static final Duration TICK = Duration.ofSeconds(1);

    /** Width of the status line when the terminal does not tell its width. */
    static final int DEFAULT_WIDTH = 79;

    /** Maven's line for the module it starts to build, e.g. {@code [INFO] Building order-domain 1.0 [3/9]}. */
    private static final Pattern MODULE = Pattern.compile("\\[INFO\\] Building (\\S+) \\S+\\s+\\[(\\d+/\\d+)\\]");

    private final PrintWriter out;

    private final Path workspaceDirectory;

    private final boolean terminal;

    private final LongSupplier clock;

    private final int width;

    private String application;

    private Step step;

    private long stepStart;

    private long lastSign;

    private String module;

    private int done;

    private int total;

    private String item;

    /** What the status line names as running, e.g. {@code building}; {@code null} between the applications. */
    private String activity;

    private long lastDraw;

    private int statusLength;

    /**
     * Creates the observer for the console of this process.
     *
     * @param out                where to write
     * @param workspaceDirectory folder of the workspace file; output directories are shown relative to it
     */
    public ConsoleProgress(final PrintWriter out, final Path workspaceDirectory) {
        this(out, workspaceDirectory, isTerminal(), System::nanoTime, terminalWidth());
        if (terminal) {
            startTicking();
        }
    }

    /**
     * Creates the observer with given console properties, e.g. in tests.
     *
     * @param out                where to write
     * @param workspaceDirectory folder of the workspace file
     * @param terminal           {@code true} to show an overwritten status line
     * @param clock              current time in nanoseconds
     * @param width              maximum length of the status line
     */
    ConsoleProgress(final PrintWriter out, final Path workspaceDirectory, final boolean terminal,
            final LongSupplier clock, final int width) {
        this.out = Objects.requireNonNull(out, "out");
        this.workspaceDirectory = Objects.requireNonNull(workspaceDirectory, "workspaceDirectory");
        this.terminal = terminal;
        this.clock = Objects.requireNonNull(clock, "clock");
        this.width = width;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public synchronized void stepStarted(final String name, final Step started) {
        application = name;
        step = started;
        activity = verb(started);
        item = null;
        stepStart = clock.getAsLong();
        lastSign = stepStart;
        module = null;
        done = 0;
        total = 0;
        if (terminal) {
            status();
        } else {
            out.println(prefix(name) + verb(started) + " ...");
            out.flush();
        }
    }

    /**
     * Shows on a terminal how many items of the running step are done and which one is being worked on; redrawn at
     * most every {@link #REDRAW} and when the step reaches its total. Without a terminal it writes nothing, as it is
     * called very often.
     *
     * @param name     name of the application
     * @param counted  the step
     * @param count    number of items done
     * @param all      number of all items
     * @param itemName the item being worked on now; {@code null} when done or unknown
     */
    @Override
    public synchronized void stepProgress(final String name, final Step counted, final int count, final int all,
            final String itemName) {
        if (!terminal || counted != step) {
            return;
        }
        done = count;
        total = all;
        item = count >= all ? null : itemName;
        if (count >= all || clock.getAsLong() - lastDraw >= REDRAW.toNanos()) {
            status();
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public synchronized void buildActivity(final String name, final String line) {
        final Matcher matcher = MODULE.matcher(line);
        if (matcher.find()) {
            module = matcher.group(1) + " [" + matcher.group(2) + "]";
        }
        if (terminal) {
            status();
            return;
        }
        final long now = clock.getAsLong();
        if (now - lastSign >= HEARTBEAT.toNanos()) {
            lastSign = now;
            out.println(prefix(name) + "still building (" + duration(Duration.ofNanos(now - stepStart))
                + (module == null ? "" : ", " + module) + ")");
            out.flush();
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public synchronized void buildOutputLine(final String name, final String line) {
        clearStatus();
        out.println(prefix(name) + line);
        status();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public synchronized void buildFinished(final String name, final BuildRun build) {
        clearStatus();
        final String duration = duration(build.duration());
        if (build.successful()) {
            out.println(prefix(name) + "build ok (" + duration + ")");
        } else if (build.timedOut()) {
            out.println(prefix(name) + "build stopped at its time limit (" + duration + ")");
        } else {
            out.println(prefix(name) + "build failed (exit " + build.exitCode() + ", " + duration + ")");
        }
        step = null;
        activity = null;
        out.flush();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public synchronized void applicationFinished(final ApplicationResult result) {
        clearStatus();
        step = null;
        activity = null;
        if (result.failed()) {
            out.println(prefix(result.name()) + outcome(result));
            result.failure().logTail().forEach(line -> out.println("    " + line));
            if (!result.failure().logTail().isEmpty() && result.buildLog() != null) {
                out.println("    ... (last " + result.failure().logTail().size() + " lines; complete: "
                    + relativeFile(result.buildLog()) + ")");
            }
        } else {
            out.println(prefix(result.name()) + result.fileCount() + " files -> " + relative(result.outputDirectory())
                + (result.fromSources() ? " from sources" : "")
                + (result.warningCount() > 0 ? " (" + result.warningCount() + " warning(s))" : ""));
        }
        out.flush();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public synchronized void applicationAnalysed(final String name, final AnalysisResult result) {
        clearStatus();
        step = null;
        activity = null;
        final String profile = "profile " + result.selectedProfile() + " (" + String.format(Locale.ROOT, "%.2f",
            result.score()) + ")";
        if (result.partial()) {
            out.println(prefix(name) + "analysis: partial - " + profile + ", only certain roles; see "
                + relativeFile(result.report()));
        } else if (result.agreement() != null) {
            out.println(prefix(name) + "analysis: " + profile + ", agreement with the configuration "
                + String.format(Locale.ROOT, "%.1f", result.agreement() * 100) + " % (" + result.deviations()
                + " deviations)");
        } else {
            out.println(prefix(name) + "analysis: " + profile + ", " + result.typesWithRole() + " of "
                + result.typesInScope() + " types with a role, " + result.openTypes() + " open");
        }
        if (result.existingProblem() != null && result.agreement() == null) {
            out.println(prefix(name) + "no comparison: " + result.existingProblem());
        }
        final Path written = result.configurationWritten() != null ? result.configurationWritten()
            : result.proposalFile();
        if (written != null) {
            out.println(prefix(name) + "wrote " + relativeFile(written));
        }
        out.flush();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public synchronized void contextStarted(final String name) {
        application = name;
        step = null;
        activity = CONTEXT;
        item = null;
        module = null;
        done = 0;
        total = 0;
        stepStart = clock.getAsLong();
        if (terminal) {
            status();
        } else {
            out.println(prefix(name) + CONTEXT + " ...");
            out.flush();
        }
    }

    /**
     * Writes whether an application not selected for the run could be read for the use case continuations.
     *
     * @param name name of the application
     * @param read {@code true} if it was read
     */
    @Override
    public synchronized void contextFinished(final String name, final boolean read) {
        clearStatus();
        step = null;
        activity = null;
        out.println(prefix(name) + (read ? "read for use case continuations"
            : "could not be read for use case continuations"));
        out.flush();
    }

    /** Writes that the deliveries of the workspace are read. */
    @Override
    public synchronized void deliveriesStarted() {
        application = SYSTEM;
        step = null;
        activity = DELIVERIES;
        item = null;
        module = null;
        done = 0;
        total = 0;
        stepStart = clock.getAsLong();
        if (terminal) {
            status();
        } else {
            out.println(prefix(SYSTEM) + DELIVERIES + " ...");
            out.flush();
        }
    }

    /**
     * Shows how far reading the deliveries is.
     *
     * @param count number of deliveries done
     * @param all   number of all deliveries
     * @param now   the delivery being rendered now; {@code null} when done
     */
    @Override
    public synchronized void deliveriesProgress(final int count, final int all, final String now) {
        done = count;
        total = all;
        item = now;
        if (terminal && clock.getAsLong() - lastDraw >= REDRAW.toNanos()) {
            status();
        }
    }

    /**
     * Writes how many deliveries were read and rendered.
     *
     * @param deliveries number of deliveries read
     * @param rendered   number of them rendered
     */
    @Override
    public synchronized void deliveriesFinished(final int deliveries, final int rendered) {
        clearStatus();
        activity = null;
        out.println(prefix(SYSTEM) + deliveries + (deliveries == 1 ? " delivery" : " deliveries") + " read, "
            + rendered + " rendered");
        out.flush();
    }

    /**
     * Writes how the system overview came out.
     *
     * @param result the result of the system overview
     */
    @Override
    public synchronized void systemFinished(final SystemResult result) {
        clearStatus();
        step = null;
        activity = null;
        out.println(prefix("system") + "overview " + ascii(result.describe())
            + (result.output() == null || result.skipped() ? "" : " -> " + relative(result.output())));
        out.flush();
    }

    /**
     * Replaces the typographic characters of texts from the model with ASCII, so that every console code page shows
     * them.
     *
     * @param text the text, may be {@code null}
     * @return the text with {@code -}, {@code ...} and {@code ->} for dash, ellipsis and arrow
     */
    static String ascii(final String text) {
        return text == null ? null : text.replace("–", "-").replace("—", "-").replace("…", "...")
            .replace("→", "->");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public synchronized void applicationFailed(final String name, final ApplicationFailure failure) {
        clearStatus();
        step = null;
        activity = null;
        out.println(prefix(name) + "failed - " + failure.stage().name().toLowerCase(Locale.ROOT) + ": "
            + ascii(failure.message()));
        failure.logTail().forEach(line -> out.println("    " + line));
        out.flush();
    }

    /**
     * Describes the outcome of an application in one line.
     *
     * @param result the result
     * @return e.g. {@code successful}, {@code with findings - 3 warning(s)} or {@code failed - build: ...}
     */
    static String outcome(final ApplicationResult result) {
        return switch (result.outcome()) {
            case SUCCESSFUL -> "successful";
            case WITH_FINDINGS -> "with findings - " + result.warningCount() + " warning(s)";
            case FAILED -> "failed - " + result.failure().stage().name().toLowerCase(Locale.ROOT) + ": "
                + ascii(result.failure().message());
        };
    }

    /**
     * Prefix of a line about an application.
     *
     * @param application name of the application
     * @return {@code [name] }
     */
    static String prefix(final String application) {
        return "[" + application + "] ";
    }

    /**
     * Formats a duration of a build like {@code 1m12s} or {@code 0m31s}.
     *
     * @param duration the duration
     * @return minutes and seconds; hours are counted as minutes
     */
    static String duration(final Duration duration) {
        final long seconds = Math.round(duration.toMillis() / 1000.0);
        return seconds / 60 + "m" + String.format(Locale.ROOT, "%02d", seconds % 60) + "s";
    }

    /**
     * Names a step for the progress lines.
     *
     * @param step the step
     * @return e.g. {@code building}
     */
    static String verb(final Step step) {
        return switch (step) {
            case BUILD -> "building";
            case RESOLUTION -> "resolving artifacts";
            case ANALYSIS -> "analysing";
            case OUTPUT -> "writing outputs";
        };
    }

    private void status() {
        if (!terminal || activity == null) {
            return;
        }
        final long now = clock.getAsLong();
        String text = prefix(application) + activity + " ... " + duration(Duration.ofNanos(now - stepStart))
            + (total > 0 ? "  " + done + "/" + total : "") + (item == null ? "" : "  " + item)
            + (module == null ? "" : "  " + module);
        if (text.length() > width) {
            text = text.substring(0, width);
        }
        out.print("\r" + text + " ".repeat(Math.max(0, statusLength - text.length())));
        statusLength = text.length();
        lastDraw = now;
        out.flush();
    }

    /** Redraws the status line every {@link #TICK} on a daemon thread, so that the time runs on during long steps. */
    private void startTicking() {
        final ScheduledExecutorService ticker = Executors.newSingleThreadScheduledExecutor(runnable -> {
            final Thread thread = new Thread(runnable, "dddlens-status");
            thread.setDaemon(true);
            return thread;
        });
        ticker.scheduleAtFixedRate(this::tick, TICK.toMillis(), TICK.toMillis(), TimeUnit.MILLISECONDS);
    }

    /** Redraws the status line while a step runs; between the applications it draws nothing. */
    synchronized void tick() {
        status();
    }

    private void clearStatus() {
        if (statusLength > 0) {
            out.print("\r" + " ".repeat(statusLength) + "\r");
            statusLength = 0;
        }
    }

    private static boolean isTerminal() {
        final Console console = System.console();
        return console != null && console.isTerminal();
    }

    private static int terminalWidth() {
        try {
            final int columns = Integer.parseInt(System.getenv().getOrDefault("COLUMNS", ""));
            return columns > 10 ? columns - 1 : DEFAULT_WIDTH;
        } catch (final NumberFormatException e) {
            return DEFAULT_WIDTH;
        }
    }

    private String relativeFile(final Path file) {
        try {
            return workspaceDirectory.relativize(file).toString().replace('\\', '/');
        } catch (final IllegalArgumentException e) {
            return file.toString();
        }
    }

    private String relative(final Path directory) {
        final String path = relativeFile(directory);
        return path.isEmpty() ? "." : path + "/";
    }
}
