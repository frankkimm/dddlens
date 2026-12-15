package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeWorkspaceUseCase;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareCodeStatesUseCase;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareModelsUseCase;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareWorkspaceUseCase;
import de.kimmlingen.dddlens.application.correction.port.in.ShowEffectiveConfigurationUseCase;
import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionInfo;
import de.kimmlingen.dddlens.application.rolemodel.model.PluginSettings;
import de.kimmlingen.dddlens.application.workspace.port.in.ClearCopiesUseCase;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceUseCase;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import picocli.CommandLine;
import picocli.CommandLine.Command;

/**
 * Entry point of the command line {@code dddlens}.
 */
@Command(name = "dddlens", mixinStandardHelpOptions = true, versionProvider = DddlensCommand.Version.class,
    description = "Makes the domain-driven design of Java applications visible.",
    footer = {"", "The web UI: dddlens ui [<workspace file>] [--host <host>] [--port <port>] [--no-browser] "
        + "[--run-only]", "(java -jar dddlens-<version>.jar ui …, started by the start artifact)."})
public class DddlensCommand {

    /**
     * Creates the command.
     */
    public DddlensCommand() {
        // the work is done by the subcommands
    }

    /**
     * Starts the command line and exits with its exit code.
     *
     * @param args arguments
     */
    public static void main(final String[] args) {
        DddlensRunner.prepareMachine();
        // in the encoding of the console (stdout.encoding), e.g. cp850 on Windows, not fixed UTF-8
        System.exit(run(args, new PrintWriter(new OutputStreamWriter(System.out, System.out.charset()), true),
            new PrintWriter(new OutputStreamWriter(System.err, System.err.charset()), true)));
    }

    /**
     * Runs the command line with the use cases of the composition root, wired once the arguments are read: with the
     * extensions of the workspace file and of the options {@code --plugin} and {@code --disable-plugin}.
     *
     * @param args arguments
     * @param out  standard output
     * @param err  error output
     * @return exit code: {@code 0} success, {@code 1} an application failed or a condition is met, {@code 2}
     *     invalid input, {@code 3} a partial proposal of the analysis
     */
    public static int run(final String[] args, final PrintWriter out, final PrintWriter err) {
        final PluginChoice plugins = new PluginChoice();
        final Supplier<DddlensRunner> runner = new Supplier<>() {

            private DddlensRunner wired;

            @Override
            public DddlensRunner get() {
                if (wired == null) {
                    final PluginSettings workspace = plugins.workspace() == null
                        || !Files.isRegularFile(plugins.workspace()) ? PluginSettings.NONE
                            : DddlensRunner.plugins(plugins.workspace());
                    wired = new DddlensRunner(workspace.and(plugins.commandLine()));
                }
                return wired;
            }
        };
        return execute(args, out, err, () -> runner.get().runWorkspace(), () -> runner.get().compareModels(),
            () -> runner.get().compareWorkspace(), () -> runner.get().analyzeWorkspace(),
            () -> runner.get().compareCodeStates(), () -> runner.get().clearCopies(),
            () -> runner.get().showEffectiveConfiguration(), plugins,
            () -> runner.get().extensions());
    }

    /**
     * Runs the command line.
     *
     * @param args         arguments
     * @param out          standard output
     * @param err          error output
     * @param runWorkspace use case that runs a workspace, created only when needed
     * @return exit code: {@code 0} success, {@code 1} an application failed, {@code 2} invalid input
     */
    public static int execute(final String[] args, final PrintWriter out, final PrintWriter err,
            final Supplier<RunWorkspaceUseCase> runWorkspace) {
        return execute(args, out, err, runWorkspace, () -> {
            throw new IllegalStateException("no comparison of exports wired");
        }, () -> {
            throw new IllegalStateException("no comparison of workspaces wired");
        });
    }

    /**
     * Runs the command line with all use cases.
     *
     * @param args             arguments
     * @param out              standard output
     * @param err              error output
     * @param runWorkspace     use case that runs a workspace, created only when needed
     * @param compareModels    use case that compares two exports, created only when needed
     * @param compareWorkspace use case that compares two states of a workspace, created only when needed
     * @return exit code: {@code 0} success, {@code 1} an application failed or a condition is met, {@code 2}
     *     invalid input
     */
    public static int execute(final String[] args, final PrintWriter out, final PrintWriter err,
            final Supplier<RunWorkspaceUseCase> runWorkspace, final Supplier<CompareModelsUseCase> compareModels,
            final Supplier<CompareWorkspaceUseCase> compareWorkspace) {
        return execute(args, out, err, runWorkspace, compareModels, compareWorkspace, () -> {
            throw new IllegalStateException("no analysis wired");
        });
    }

    /**
     * Runs the command line with all use cases, including the analysis.
     *
     * @param args             arguments
     * @param out              standard output
     * @param err              error output
     * @param runWorkspace     use case that runs a workspace, created only when needed
     * @param compareModels    use case that compares two exports, created only when needed
     * @param compareWorkspace use case that compares two states of a workspace, created only when needed
     * @param analyzeWorkspace use case that proposes the configurations of a workspace, created only when needed
     * @return exit code: {@code 0} success, {@code 1} an application failed or a condition is met, {@code 2}
     *     invalid input, {@code 3} a partial proposal of the analysis
     */
    public static int execute(final String[] args, final PrintWriter out, final PrintWriter err,
            final Supplier<RunWorkspaceUseCase> runWorkspace, final Supplier<CompareModelsUseCase> compareModels,
            final Supplier<CompareWorkspaceUseCase> compareWorkspace,
            final Supplier<AnalyzeWorkspaceUseCase> analyzeWorkspace) {
        return execute(args, out, err, runWorkspace, compareModels, compareWorkspace, analyzeWorkspace, () -> {
            throw new IllegalStateException("no comparison of code states wired");
        }, () -> {
            throw new IllegalStateException("no clearing of copies wired");
        });
    }

    /**
     * Runs the command line with all use cases, including the comparison of two states of the code.
     *
     * @param args              arguments
     * @param out               standard output
     * @param err               error output
     * @param runWorkspace      use case that runs a workspace, created only when needed
     * @param compareModels     use case that compares two exports, created only when needed
     * @param compareWorkspace  use case that compares two states of a workspace, created only when needed
     * @param analyzeWorkspace  use case that proposes the configurations of a workspace, created only when needed
     * @param compareCodeStates use case that compares two states of the code of an application, created only when
     *                          needed
     * @param clearCopies       use case that lists and removes copies of states, created only when needed
     * @return exit code: {@code 0} success, {@code 1} an application failed or a condition is met, {@code 2}
     *     invalid input, {@code 3} a partial proposal of the analysis
     */
    public static int execute(final String[] args, final PrintWriter out, final PrintWriter err,
            final Supplier<RunWorkspaceUseCase> runWorkspace, final Supplier<CompareModelsUseCase> compareModels,
            final Supplier<CompareWorkspaceUseCase> compareWorkspace,
            final Supplier<AnalyzeWorkspaceUseCase> analyzeWorkspace,
            final Supplier<CompareCodeStatesUseCase> compareCodeStates,
            final Supplier<ClearCopiesUseCase> clearCopies) {
        return execute(args, out, err, runWorkspace, compareModels, compareWorkspace, analyzeWorkspace,
            compareCodeStates, clearCopies, new PluginChoice(), List::of);
    }

    /**
     * Runs the command line with all use cases and the extensions of the run: the commands note the extensions they
     * name before the use cases are wired, and {@code --version} lists the extensions found.
     *
     * @param args              arguments
     * @param out               standard output
     * @param err               error output
     * @param runWorkspace      use case that runs a workspace, created only when needed
     * @param compareModels     use case that compares two exports, created only when needed
     * @param compareWorkspace  use case that compares two states of a workspace, created only when needed
     * @param analyzeWorkspace  use case that proposes the configurations of a workspace, created only when needed
     * @param compareCodeStates use case that compares two states of the code of an application, created only when
     *                          needed
     * @param clearCopies       use case that lists and removes copies of states, created only when needed
     * @param plugins           receives the extensions the command names, before a use case is created
     * @param extensions        the extensions of the run, asked for by {@code --version}
     * @return exit code: {@code 0} success, {@code 1} an application failed or a condition is met, {@code 2}
     *     invalid input, {@code 3} a partial proposal of the analysis
     */
    public static int execute(final String[] args, final PrintWriter out, final PrintWriter err,
            final Supplier<RunWorkspaceUseCase> runWorkspace, final Supplier<CompareModelsUseCase> compareModels,
            final Supplier<CompareWorkspaceUseCase> compareWorkspace,
            final Supplier<AnalyzeWorkspaceUseCase> analyzeWorkspace,
            final Supplier<CompareCodeStatesUseCase> compareCodeStates,
            final Supplier<ClearCopiesUseCase> clearCopies, final PluginChoice plugins,
            final Supplier<List<ExtensionInfo>> extensions) {
        return execute(args, out, err, runWorkspace, compareModels, compareWorkspace, analyzeWorkspace,
            compareCodeStates, clearCopies, () -> {
                throw new UnsupportedOperationException("config is not wired");
            }, plugins, extensions);
    }

    /**
     * Runs the command line with all use cases, including the one behind {@code config --effective}, and the
     * extensions of the run.
     *
     * @param args              arguments
     * @param out               standard output
     * @param err               error output
     * @param runWorkspace      use case that runs a workspace, created only when needed
     * @param compareModels     use case that compares two exports, created only when needed
     * @param compareWorkspace  use case that compares two states of a workspace, created only when needed
     * @param analyzeWorkspace  use case that proposes the configurations of a workspace, created only when needed
     * @param compareCodeStates use case that compares two states of the code of an application, created only when
     *                          needed
     * @param clearCopies       use case that lists and removes copies of states, created only when needed
     * @param showEffective     use case that shows the effective configuration, created only when needed
     * @param plugins           receives the extensions the command names, before a use case is created
     * @param extensions        the extensions of the run, asked for by {@code --version}
     * @return exit code: {@code 0} success, {@code 1} an application failed or a condition is met, {@code 2}
     *     invalid input, {@code 3} a partial proposal of the analysis
     */
    public static int execute(final String[] args, final PrintWriter out, final PrintWriter err,
            final Supplier<RunWorkspaceUseCase> runWorkspace, final Supplier<CompareModelsUseCase> compareModels,
            final Supplier<CompareWorkspaceUseCase> compareWorkspace,
            final Supplier<AnalyzeWorkspaceUseCase> analyzeWorkspace,
            final Supplier<CompareCodeStatesUseCase> compareCodeStates,
            final Supplier<ClearCopiesUseCase> clearCopies,
            final Supplier<ShowEffectiveConfigurationUseCase> showEffective, final PluginChoice plugins,
            final Supplier<List<ExtensionInfo>> extensions) {
        final CommandLine commandLine = new CommandLine(new DddlensCommand())
            .addSubcommand("run", new RunCommand(runWorkspace))
            .addSubcommand("diff", new DiffCommand(compareModels, compareWorkspace, compareCodeStates))
            .addSubcommand("analyze", new AnalyzeCommand(analyzeWorkspace))
            .addSubcommand("clean", new CleanCommand(clearCopies))
            .addSubcommand("config", new ConfigCommand(showEffective))
            .addSubcommand("install", new InstallCommand(DddlensRunner::machine));
        commandLine.setOut(out);
        commandLine.setErr(err);
        commandLine.setParameterExceptionHandler((exception, arguments) -> {
            err.println(exception.getMessage());
            exception.getCommandLine().usage(err);
            return RunCommand.INVALID_INPUT;
        });
        commandLine.setExecutionExceptionHandler((exception, command, parseResult) -> {
            err.println(exception.getMessage());
            return RunCommand.FAILED;
        });
        commandLine.getCommandSpec().versionProvider(new Version(extensions));
        final CommandLine.IExecutionStrategy run = new CommandLine.RunLast();
        commandLine.setExecutionStrategy(parseResult -> {
            CommandLine.ParseResult last = parseResult;
            while (last.hasSubcommand()) {
                last = last.subcommand();
            }
            if (last.commandSpec().userObject() instanceof UsesPlugins command) {
                plugins.choose(command.pluginWorkspace(), command.pluginOptions().settings());
            }
            return run.execute(parseResult);
        });
        return commandLine.execute(args);
    }

    /**
     * Version from the manifest of the jar, followed by the extensions: identifier, kind, version, origin and
     * whether they are switched on.
     */
    static final class Version implements CommandLine.IVersionProvider {

        private final Supplier<List<ExtensionInfo>> extensions;

        /**
         * Creates the provider without extensions, as picocli does from the annotation.
         */
        Version() {
            this(List::of);
        }

        /**
         * Creates the provider.
         *
         * @param extensions the extensions of the run
         */
        Version(final Supplier<List<ExtensionInfo>> extensions) {
            this.extensions = extensions;
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public String[] getVersion() {
            final String version = DddlensCommand.class.getPackage().getImplementationVersion();
            final List<String> lines = new ArrayList<>();
            lines.add("dddlens " + (version == null ? "(development)" : version));
            final List<ExtensionInfo> found = extensions.get();
            if (!found.isEmpty()) {
                lines.add("extensions:");
                for (final ExtensionInfo extension : found) {
                    lines.add("  " + extension.id() + " (" + extension.kind() + ") " + extension.version() + ", "
                        + extension.origin().label() + (extension.source().isEmpty() ? "" : " " + extension.source())
                        + (extension.enabled() ? "" : ", switched off"));
                }
            }
            return lines.toArray(String[]::new);
        }
    }
}
