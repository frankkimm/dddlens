package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.port.in.AnalyzeWorkspaceUseCase;
import de.kimmlingen.dddlens.application.port.in.ClearCopiesUseCase;
import de.kimmlingen.dddlens.application.port.in.CompareCodeStatesUseCase;
import de.kimmlingen.dddlens.application.port.in.CompareModelsUseCase;
import de.kimmlingen.dddlens.application.port.in.CompareWorkspaceUseCase;
import de.kimmlingen.dddlens.application.port.in.RunWorkspaceUseCase;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.util.function.Supplier;
import picocli.CommandLine;
import picocli.CommandLine.Command;

/**
 * Entry point of the command line {@code dddlens}.
 */
@Command(name = "dddlens", mixinStandardHelpOptions = true, versionProvider = DddlensCommand.Version.class,
    description = "Makes the domain-driven design of Java applications visible.")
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
        final Supplier<DddlensRunner> runner = new Supplier<>() {

            private DddlensRunner wired;

            @Override
            public DddlensRunner get() {
                if (wired == null) {
                    wired = new DddlensRunner();
                }
                return wired;
            }
        };
        // in the encoding of the console (stdout.encoding), e.g. cp850 on Windows, not fixed UTF-8
        System.exit(execute(args, new PrintWriter(new OutputStreamWriter(System.out, System.out.charset()), true),
            new PrintWriter(new OutputStreamWriter(System.err, System.err.charset()), true),
            () -> runner.get().runWorkspace(), () -> runner.get().compareModels(),
            () -> runner.get().compareWorkspace(), () -> runner.get().analyzeWorkspace(),
            () -> runner.get().compareCodeStates(), () -> runner.get().clearCopies()));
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
        final CommandLine commandLine = new CommandLine(new DddlensCommand())
            .addSubcommand("run", new RunCommand(runWorkspace))
            .addSubcommand("diff", new DiffCommand(compareModels, compareWorkspace, compareCodeStates))
            .addSubcommand("analyze", new AnalyzeCommand(analyzeWorkspace))
            .addSubcommand("clean", new CleanCommand(clearCopies));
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
        return commandLine.execute(args);
    }

    /**
     * Version from the manifest of the jar.
     */
    static final class Version implements CommandLine.IVersionProvider {

        /**
         * {@inheritDoc}.
         */
        @Override
        public String[] getVersion() {
            final String version = DddlensCommand.class.getPackage().getImplementationVersion();
            return new String[] {"dddlens " + (version == null ? "(development)" : version)};
        }
    }
}
