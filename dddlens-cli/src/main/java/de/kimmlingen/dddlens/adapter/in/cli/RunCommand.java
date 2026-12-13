package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceUseCase;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.Build;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import picocli.CommandLine.Command;
import picocli.CommandLine.ITypeConverter;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

/**
 * {@code dddlens run}: documents the applications of a workspace file.
 */
@Command(name = "run", mixinStandardHelpOptions = true,
    description = "Documents the applications of a workspace file.")
public class RunCommand implements Callable<Integer>, UsesPlugins {

    @Mixin
    private PluginOptions pluginOptions = new PluginOptions();

    /** Exit code: every application documented. */
    public static final int SUCCESSFUL = 0;

    /** Exit code: at least one application failed. */
    public static final int FAILED = 1;

    /** Exit code: invalid arguments or workspace file; nothing processed. */
    public static final int INVALID_INPUT = 2;

    /** Default name of the workspace file. */
    public static final String DEFAULT_WORKSPACE = "dddlens-workspace.yaml";

    private final Supplier<RunWorkspaceUseCase> runWorkspace;

    @Spec
    private CommandSpec spec;

    @Parameters(index = "0", arity = "0..1", paramLabel = "<workspace-file>",
        description = "Workspace file; default: ./" + DEFAULT_WORKSPACE)
    private Path workspaceFile;

    @Option(names = {"-a", "--application"}, paramLabel = "<name>",
        description = "Only this application; may be repeated.")
    private List<String> applications;

    @Option(names = "--no-build", description = "Run no build commands; analyse the existing artifacts.")
    private boolean noBuild;

    @Option(names = "--build-timeout", paramLabel = "<duration>", converter = TimeoutConverter.class,
        description = "Time limit of builds without their own, e.g. 90s, 20m, 1h; default: 30m.")
    private Duration buildTimeout;

    @Option(names = {"-v", "--verbose"}, description = "Pass the output of the builds on line by line.")
    private boolean verbose;

    @Option(names = "--local-repository", paramLabel = "<directory>",
        description = "Other local Maven repository.")
    private Path localRepository;

    @Option(names = "--settings", paramLabel = "<file>", description = "Other Maven settings file.")
    private Path settings;

    @Option(names = "--source", paramLabel = "<auto|classes|sources>", converter = SourceConverter.class,
        description = "Read classes or sources for all applications; default: as in the workspace file (auto).")
    private SourceSelection source;

    @Option(names = "--checkouts", paramLabel = "<directory>",
        description = "Folder for fetched repositories; default: .dddlens/repositories next to the workspace file.")
    private Path checkouts;

    @Option(names = "--no-fetch", description = "Fetch no repositories; use existing copies only.")
    private boolean noFetch;

    @Option(names = "--no-cache", description = "Render the images of BPMN models again instead of taking them "
        + "from cache/bpmn of the central folder (~/.dddlens or DDDLENS_HOME).")
    private boolean noCache;

    @Option(names = "--current", description = "Analyse what the project directories have checked out, also where "
        + "the workspace file fixes a commit or tag.")
    private boolean current;

    /**
     * Creates the command.
     *
     * @param runWorkspace use case that runs a workspace, created only when the command runs
     */
    public RunCommand(final Supplier<RunWorkspaceUseCase> runWorkspace) {
        this.runWorkspace = Objects.requireNonNull(runWorkspace, "runWorkspace");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public PluginOptions pluginOptions() {
        return pluginOptions;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Path pluginWorkspace() {
        return (workspaceFile == null ? Path.of(RunCommand.DEFAULT_WORKSPACE) : workspaceFile).toAbsolutePath()
            .normalize();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Integer call() {
        final PrintWriter out = spec.commandLine().getOut();
        final PrintWriter err = spec.commandLine().getErr();
        final Path file = (workspaceFile == null ? Path.of(DEFAULT_WORKSPACE) : workspaceFile).toAbsolutePath()
            .normalize();
        final RunOptions options = new RunOptions(noBuild, verbose, buildTimeout,
            new RepositorySettings(localRepository, settings), source, checkouts, !noFetch, current)
            .withCache(!noCache);
        out.println("dddlens - workspace " + file);
        out.flush();
        final WorkspaceResult result;
        try {
            result = runWorkspace.get().execute(new RunWorkspaceCommand(file,
                applications == null ? null : new LinkedHashSet<>(applications), options,
                new ConsoleProgress(out, file.getParent())));
        } catch (final DddlensException e) {
            err.println(e.getMessage());
            return DddlensException.INVALID_WORKSPACE.equals(e.code()) ? INVALID_INPUT : FAILED;
        }
        summary(out, result);
        return result.successful() ? SUCCESSFUL : FAILED;
    }

    private static void summary(final PrintWriter out, final WorkspaceResult result) {
        final int width = result.applications().stream().mapToInt(app -> app.name().length()).max().orElse(0);
        out.println();
        out.println("Summary");
        for (final ApplicationResult application : result.applications()) {
            out.println("  " + pad(application.name(), width) + "  " + ConsoleProgress.outcome(application));
        }
        if (result.system() != null) {
            out.println("  " + pad("(system)", width) + "  " + ConsoleProgress.ascii(result.system().describe()));
        }
        if (result.index() != null) {
            out.println("Entry page: " + result.index());
        }
        out.flush();
    }

    private static String pad(final String text, final int width) {
        return text + " ".repeat(Math.max(0, width - text.length()));
    }

    /**
     * Converts the name of a source selection: {@code auto}, {@code classes} or {@code sources}.
     */
    static final class SourceConverter implements ITypeConverter<SourceSelection> {

        /**
         * {@inheritDoc}.
         */
        @Override
        public SourceSelection convert(final String value) {
            return SourceSelection.ofFileName(value).orElseThrow(() -> new IllegalArgumentException(
                "unknown source '" + value + "'; use auto, classes or sources"));
        }
    }

    /**
     * Converts {@code 90s}, {@code 20m}, {@code 1h} or {@code 1h30m}.
     */
    static final class TimeoutConverter implements ITypeConverter<Duration> {

        /**
         * {@inheritDoc}.
         */
        @Override
        public Duration convert(final String value) {
            final Duration duration = Build.parseTimeout(value);
            if (duration.isZero()) {
                throw new IllegalArgumentException("build timeout must be positive: " + value);
            }
            return duration;
        }
    }
}
