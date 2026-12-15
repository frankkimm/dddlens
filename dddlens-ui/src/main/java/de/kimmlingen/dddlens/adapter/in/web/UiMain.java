package de.kimmlingen.dddlens.adapter.in.web;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.PluginSettings;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.awt.Desktop;
import java.io.IOException;
import java.io.PrintStream;
import java.net.BindException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Starts the web UI: {@code java -jar dddlens-<version>.jar ui [<workspace file>] [options]}; the start artifact
 * resolves this module with its dependencies and calls {@code main} with the arguments after {@code ui}.
 *
 * <ul>
 *   <li>{@code --port <n>}: port, default {@value #DEFAULT_PORT}</li>
 *   <li>{@code --host <address>}: address to bind to, default {@code 127.0.0.1}</li>
 *   <li>{@code --no-browser}: do not open the browser</li>
 *   <li>{@code --run[=<application>,…]}: run the workspace without builds before opening it</li>
 *   <li>{@code --run-only[=<application>,…]}: only run, without starting the server, e.g. to prepare a workspace;
 *       ends with {@value #RUN_FAILED} if an application failed or the system overview could not be written;
 *       unlike the command line, error findings of the overview end with 0</li>
 * </ul>
 */
public final class UiMain {

    private static final Logger LOG = LoggerFactory.getLogger(UiMain.class);

    /** Default port. */
    static final int DEFAULT_PORT = 8686;

    /** Exit code for invalid input, e.g. an unknown option or a port in use. */
    static final int INVALID_INPUT = 2;

    /** Exit code of {@code --run-only} when an application failed or the system overview could not be written. */
    static final int RUN_FAILED = 1;

    private UiMain() {
    }

    /**
     * Starts the web UI and waits until the process is stopped.
     *
     * @param args the arguments
     */
    public static void main(final String[] args) {
        final PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        final Options options;
        try {
            options = Options.parse(args);
        } catch (final IllegalArgumentException e) {
            out.println("dddlens ui: " + e.getMessage());
            out.println("Usage: dddlens ui [<workspace file>] [--port <n>] [--host <address>] [--no-browser] "
                + "[--run[=<applications>]]");
            System.exit(INVALID_INPUT);
            return;
        }
        DddlensRunner.prepareMachine();
        ServerLog.install(ServerLog.file());
        System.exit(run(options, out));
    }

    /**
     * Runs the web UI with parsed options.
     *
     * @param options the options
     * @param out     where to report
     * @return the exit code
     */
    static int run(final Options options, final PrintStream out) {
        final Started started = start(options, out);
        if (started.server() == null) {
            return started.exitCode();
        }
        final UiServer server = started.server();
        final CountDownLatch stopped = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.close();
            stopped.countDown();
        }));
        try {
            stopped.await();
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return 0;
    }

    /**
     * Runs the workspace if asked to, opens it and starts the server, without waiting.
     *
     * @param options the options
     * @param out     where to report
     * @return the running server, or no server and the exit code if the start ends here
     */
    static Started start(final Options options, final PrintStream out) {
        // The web UI opens one workspace; its section plugins applies to all runs from the UI.
        final DddlensRunner runner = new DddlensRunner(options.workspace() == null
            || !Files.isRegularFile(options.workspace()) ? PluginSettings.NONE
                : DddlensRunner.plugins(options.workspace()));
        if (options.run() != null && options.workspace() != null) {
            out.println("dddlens ui: running " + options.workspace() + " without builds …");
            final WorkspaceResult result = runner.runWorkspace().execute(new RunWorkspaceCommand(
                options.workspace(), options.run(), new RunOptions(true, false, null, null), null));
            report(result, out);
            if (options.runOnly()) {
                return new Started(null, failed(result) ? RUN_FAILED : 0);
            }
        }
        final UiUseCases useCases = new UiUseCases(runner.loadView(), runner.openWorkspace(),
            runner.readSourceFile(), runner.loadFixOptions(), runner.previewCorrection(), runner.correctAssignment(),
            runner.quickRun(), runner.loadAnalysis(), runner.startAnalysis(), runner.loadConfiguration(),
            runner.previewRuleChange(), runner.changeRules(), runner.runWorkspace(), runner.recordState(),
            runner.loadSettings(), runner.changeSettings(), runner.loadPendingChanges(), runner.discardChanges(),
            runner.commitChanges(),
            runner.loadHistory(), runner.loadComparison(), runner.loadCodeChanges(), runner.loadCodeDiff(),
            runner.inspectSources(), runner.testBuildCommand(), runner.saveWorkspace(), runner.generateConfiguration(),
            runner.loadAccessOptions(), runner.previewAccess(), runner.setAccess(), runner.compareCodeStates(),
            runner.clearCopies(), runner.loadCodeStates(), runner.checkCodeState(),
            runner.choosePath(), runner.loadApplicationFiles(), runner.readApplicationFile(), runner.checkPathDialog(),
            runner.openInIde(), runner.loadEffectiveConfiguration(), runner.setPrefix(), runner.assignChannel(),
            runner.declareExternalChannel(), runner.addProcessSource(),
            runner.assignProcessMessage(), runner.assignDeployment(), runner.fetchChartDependencies());
        if (options.workspace() != null) {
            try {
                useCases.openWorkspace().execute(options.workspace());
            } catch (final DddlensException e) {
                out.println("dddlens ui: " + e.getMessage());
                return new Started(null, INVALID_INPUT);
            }
        }
        final UiServer server = new UiServer(options.host(), options.port(), useCases, ServerLog.file(),
            DddlensRunner.machine());
        final int port;
        try {
            port = server.start();
        } catch (final RuntimeException e) {
            if (rootCause(e) instanceof BindException) {
                out.println("dddlens ui: port " + options.port() + " is in use; choose another one with --port");
                return new Started(null, INVALID_INPUT);
            }
            throw e;
        }
        if (options.workspace() != null) {
            server.prepare();
        }
        final String address = "http://" + options.host() + ":" + port + "/";
        out.println("dddlens ui " + DddlensRunner.version() + " at " + address);
        LOG.info("dddlens ui {} at {}, workspace {}, log {}", DddlensRunner.version(), address,
            options.workspace() == null ? "none" : options.workspace(), ServerLog.file());
        if (options.workspace() != null) {
            out.println("Workspace: " + options.workspace());
        }
        if (!"127.0.0.1".equals(options.host()) && !"localhost".equals(options.host())) {
            out.println("Warning: the UI is reachable from other computers at " + options.host());
        }
        if (options.browser()) {
            browse(address);
        }
        return new Started(server, 0);
    }

    /**
     * Outcome of a start.
     *
     * @param server   the running server; {@code null} if the start ended without one
     * @param exitCode exit code if there is no server
     */
    record Started(UiServer server, int exitCode) {
    }

    /**
     * Reports how a run ended as the command line does: the failed applications, and how the system overview came
     * out, with the folder only if it was written there. The lines also go to the
     * log at INFO, which reaches only its file, so that the terminal shows each line once.
     *
     * @param result the result of the run
     * @param out    where to report
     */
    static void report(final WorkspaceResult result, final PrintStream out) {
        result.applications().stream().filter(application -> application.failed()).forEach(application -> {
            out.println("[" + application.name() + "] failed - " + application.failure().stage().name()
                .toLowerCase(Locale.ROOT) + ": " + ascii(application.failure().message()));
            LOG.info("{} failed at {}: {}", application.name(), application.failure().stage(),
                application.failure().message());
        });
        if (result.system() == null) {
            return;
        }
        final String line = "[system] overview " + ascii(result.system().describe())
            + (result.system().written() ? " -> " + folder(result.workspaceFile(), result.system().output()) : "");
        out.println(line);
        LOG.info("{}", line);
    }

    /**
     * Names a folder as the command line does: relative to the folder of the workspace file, with a closing slash.
     */
    private static String folder(final Path workspaceFile, final Path directory) {
        final Path absolute = directory.toAbsolutePath().normalize();
        final Path parent = workspaceFile == null ? null : workspaceFile.toAbsolutePath().normalize().getParent();
        String text;
        try {
            text = (parent == null ? absolute : parent.relativize(absolute)).toString().replace('\\', '/');
        } catch (final IllegalArgumentException e) {
            text = absolute.toString();
        }
        return text.isEmpty() ? "." : text + "/";
    }

    /**
     * Tells whether a run failed, as on the command line: an application failed, the system overview could not be
     * written, or the written overview has error findings.
     *
     * @param result the result of the run
     * @return {@code true} if it failed
     */
    static boolean failed(final WorkspaceResult result) {
        return !result.successful();
    }

    /** The typographic characters of a text in ASCII, as the command line writes them. */
    private static String ascii(final String text) {
        return text == null ? "" : text.replace("–", "-").replace("—", "-").replace("…", "...").replace("→", "->");
    }

    private static Throwable rootCause(final Throwable throwable) {
        Throwable cause = throwable;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause;
    }

    private static void browse(final String address) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(address));
            }
        } catch (final IOException | UnsupportedOperationException | SecurityException e) {
            // the address is printed; opening the browser is a convenience
        }
    }

    /**
     * The options of a start.
     *
     * @param workspace the workspace file; {@code null} for the start page
     * @param host      address to bind to
     * @param port      port
     * @param browser   {@code true} to open the browser
     * @param run       applications to run first, empty for all; {@code null} for no run
     * @param runOnly   {@code true} to only run
     */
    record Options(Path workspace, String host, int port, boolean browser, Set<String> run, boolean runOnly) {

        /**
         * Parses the arguments.
         *
         * @param args the arguments
         * @return the options
         * @throws IllegalArgumentException for an unknown option or a missing value
         */
        static Options parse(final String[] args) {
            Path workspace = null;
            String host = "127.0.0.1";
            int port = DEFAULT_PORT;
            boolean browser = true;
            Set<String> run = null;
            boolean runOnly = false;
            for (int index = 0; index < args.length; index++) {
                final String arg = args[index];
                if ("--port".equals(arg)) {
                    port = number(value(args, ++index, arg));
                } else if ("--host".equals(arg)) {
                    host = value(args, ++index, arg);
                } else if ("--no-browser".equals(arg)) {
                    browser = false;
                } else if (arg.equals("--run") || arg.startsWith("--run=") || arg.equals("--run-only")
                    || arg.startsWith("--run-only=")) {
                    runOnly = arg.startsWith("--run-only");
                    run = arg.contains("=") ? new LinkedHashSet<>(Arrays.asList(arg.substring(arg.indexOf('=') + 1)
                        .split(","))) : Set.of();
                } else if (arg.startsWith("-")) {
                    throw new IllegalArgumentException("unknown option " + arg);
                } else if (workspace == null) {
                    workspace = Path.of(arg);
                } else {
                    throw new IllegalArgumentException("only one workspace file, got " + arg);
                }
            }
            if (run != null && workspace == null) {
                throw new IllegalArgumentException("--run needs a workspace file");
            }
            return new Options(workspace, host, port, browser, run, runOnly);
        }

        private static String value(final String[] args, final int index, final String option) {
            if (index >= args.length) {
                throw new IllegalArgumentException(option + " needs a value");
            }
            return args[index];
        }

        private static int number(final String value) {
            try {
                return Integer.parseInt(value);
            } catch (final NumberFormatException e) {
                throw new IllegalArgumentException("not a port: " + value);
            }
        }
    }
}
