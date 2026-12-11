package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.comparison.model.ApplicationDiff;
import de.kimmlingen.dddlens.application.comparison.model.CodeStatesDiff;
import de.kimmlingen.dddlens.application.comparison.model.DiffOutput;
import de.kimmlingen.dddlens.application.comparison.model.ModelDiffResult;
import de.kimmlingen.dddlens.application.comparison.model.ModelSource;
import de.kimmlingen.dddlens.application.comparison.model.WorkspaceDiff;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareCodeStatesCommand;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareCodeStatesUseCase;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareModelsCommand;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareModelsUseCase;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareWorkspaceCommand;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareWorkspaceUseCase;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import de.kimmlingen.dddlens.domain.diff.ModelDiff;
import de.kimmlingen.dddlens.domain.diff.SystemDiff;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import picocli.CommandLine.Command;
import picocli.CommandLine.ITypeConverter;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;
import picocli.CommandLine.TypeConversionException;

/**
 * {@code dddlens diff}: compares two states of the architecture, either two model exports or two git states of a
 * workspace, and writes a report for pull requests and a machine-readable result.
 */
@Command(name = "diff", mixinStandardHelpOptions = true,
    description = {"Compares two states of the architecture.",
        "  dddlens diff <from> <to>: two model exports (files or output directories)",
        "  dddlens diff --workspace <file> --from <ref> [--to <ref>] [<application>...]: two git states"})
public class DiffCommand implements Callable<Integer>, UsesPlugins {

    @Mixin
    private PluginOptions pluginOptions = new PluginOptions();

    /** Exit code: compared, with or without changes, and no condition met. */
    public static final int COMPARED = 0;

    /** Exit code: a condition of {@code --fail-on} is met. */
    public static final int CONDITION_MET = 1;

    /** Exit code: invalid input; nothing compared. */
    public static final int INVALID_INPUT = 2;

    /** Default output directory. */
    public static final String DEFAULT_OUTPUT = "dddlens-diff";

    private final Supplier<CompareModelsUseCase> compareModels;

    private final Supplier<CompareWorkspaceUseCase> compareWorkspace;

    private final Supplier<CompareCodeStatesUseCase> compareCodeStates;

    @Spec
    private CommandSpec spec;

    @Parameters(paramLabel = "<argument>", arity = "0..*",
        description = "Two exports, or with --workspace the applications to compare (default: all).")
    private List<String> arguments;

    @Option(names = "--workspace", paramLabel = "<workspace-file>",
        description = "Workspace file in a git repository; compares two git states.")
    private Path workspace;

    @Option(names = "--from", paramLabel = "<ref>",
        description = "Older state with --workspace: commit, branch or tag.")
    private String fromRef;

    @Option(names = "--to", paramLabel = "<ref>",
        description = "Newer state with --workspace; default: the working copy.")
    private String toRef;

    @Option(names = "--code", paramLabel = "<application>",
        description = "With --workspace: compare two states of the code of this application instead of two committed "
            + "states of the workspace; --from and --to name branches, tags or commits of its project directory.")
    private String code;

    @Option(names = "--no-build", description = "With --code: build no state; analyse the classes as they are.")
    private boolean noBuild;

    @Option(names = "--source", paramLabel = "<auto|classes|sources>", converter = RunCommand.SourceConverter.class,
        description = "With --code: read classes or sources for both states; default: as the workspace file says.")
    private SourceSelection source;

    @Option(names = "--output", paramLabel = "<directory>",
        description = "Directory for report and result; default: " + DEFAULT_OUTPUT + ".")
    private Path output;

    @Option(names = "--stdout", description = "Write the report to the standard output instead of files.")
    private boolean toStandardOutput;

    @Option(names = "--fail-on", paramLabel = "<conditions>", split = ",", converter = ConditionConverter.class,
        description = "Exit with 1 if one of these is met: new-unassigned, new-findings, new-errors, role-changed, "
            + "removed-type, new-system-relation, any.")
    private List<DiffCondition> failOn;

    @Option(names = "--language", paramLabel = "<en|de>", defaultValue = "en", converter = LanguageConverter.class,
        description = "Language of the report; default: en.")
    private String language;

    @Option(names = "--max-length", paramLabel = "<characters>", defaultValue = "" + DiffOutput.DEFAULT_MAX_LENGTH,
        description = "Maximum length of the report; 0 for no limit; default: " + DiffOutput.DEFAULT_MAX_LENGTH + ".")
    private int maxLength;

    /**
     * Creates the command.
     *
     * @param compareModels    use case that compares two exports, created only when the command runs
     * @param compareWorkspace use case that compares two states of a workspace, created only when the command runs
     */
    public DiffCommand(final Supplier<CompareModelsUseCase> compareModels,
            final Supplier<CompareWorkspaceUseCase> compareWorkspace) {
        this(compareModels, compareWorkspace, () -> {
            throw new IllegalStateException("no comparison of code states wired");
        });
    }

    /**
     * Creates the command with the comparison of two states of the code.
     *
     * @param compareModels     use case that compares two exports, created only when the command runs
     * @param compareWorkspace  use case that compares two states of a workspace, created only when the command runs
     * @param compareCodeStates use case that compares two states of the code of an application, created only when
     *                          the command runs
     */
    public DiffCommand(final Supplier<CompareModelsUseCase> compareModels,
            final Supplier<CompareWorkspaceUseCase> compareWorkspace,
            final Supplier<CompareCodeStatesUseCase> compareCodeStates) {
        this.compareModels = Objects.requireNonNull(compareModels, "compareModels");
        this.compareWorkspace = Objects.requireNonNull(compareWorkspace, "compareWorkspace");
        this.compareCodeStates = Objects.requireNonNull(compareCodeStates, "compareCodeStates");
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
        return null;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Integer call() {
        final PrintWriter out = spec.commandLine().getOut();
        final PrintWriter err = spec.commandLine().getErr();
        if (maxLength < 0) {
            throw new ParameterException(spec.commandLine(), "--max-length must not be negative: " + maxLength);
        }
        final Set<DiffCondition> conditions = failOn == null || failOn.isEmpty() ? Set.of() : EnumSet.copyOf(failOn);
        final DiffOutput target = new DiffOutput(output == null ? Path.of(DEFAULT_OUTPUT) : output, toStandardOutput,
            language, maxLength);
        final List<String> positional = arguments == null ? List.of() : arguments;
        try {
            if (code != null) {
                if (workspace == null || fromRef == null) {
                    throw new ParameterException(spec.commandLine(), "--code needs --workspace and --from");
                }
                final Path file = workspace.toAbsolutePath().normalize();
                final CodeStatesDiff diff = compareCodeStates.get().execute(new CompareCodeStatesCommand(file, code,
                    fromRef, toRef, new RunOptions(noBuild, false, null, null, source, null, true), conditions, target,
                    new ConsoleProgress(out, file.getParent())));
                if (diff.sameCommit()) {
                    out.println(code + "  both states are commit " + diff.from().commit().substring(0, 12)
                        + "; nothing to compare");
                    out.flush();
                    return COMPARED;
                }
                final ModelDiffResult result = diff.diff();
                return finish(out, err, result.report(), result.writtenFiles(), result.metConditions(),
                    List.of(line(code + "  " + fromRef + " (" + diff.from().commit().substring(0, 12) + ") -> "
                        + (toRef == null ? "HEAD" : toRef) + " (" + diff.to().commit().substring(0, 12) + ")",
                        result.diff())));
            }
            if (noBuild || source != null) {
                throw new ParameterException(spec.commandLine(), "--no-build and --source need --code");
            }
            if (workspace != null) {
                if (fromRef == null) {
                    throw new ParameterException(spec.commandLine(), "--workspace needs --from");
                }
                final WorkspaceDiff diff = compareWorkspace.get().execute(new CompareWorkspaceCommand(workspace,
                    fromRef, toRef, new LinkedHashSet<>(positional), conditions, target));
                return finish(out, err, diff.report(), diff.writtenFiles(), diff.metConditions(), workspaceLines(diff));
            }
            if (fromRef != null || toRef != null) {
                throw new ParameterException(spec.commandLine(), "--from and --to need --workspace");
            }
            if (positional.size() != 2) {
                throw new ParameterException(spec.commandLine(), "expected two exports <from> <to>, got "
                    + positional.size());
            }
            final ModelDiffResult result = compareModels.get().execute(new CompareModelsCommand(
                source(positional.get(0)), source(positional.get(1)), conditions, target));
            return finish(out, err, result.report(), result.writtenFiles(), result.metConditions(),
                List.of(line(result.diff().toBasePackage(), result.diff())));
        } catch (final DddlensException e) {
            err.println(e.getMessage());
            err.flush();
            return INVALID_INPUT;
        }
    }

    private int finish(final PrintWriter out, final PrintWriter err, final Document report, final List<Path> files,
            final Map<DiffCondition, Integer> met, final List<String> lines) {
        final String failed = met.entrySet().stream().map(entry -> entry.getKey().text() + " (" + entry.getValue()
            + ")").collect(Collectors.joining(", "));
        if (toStandardOutput) {
            out.print(report.content());
            out.flush();
            if (!met.isEmpty()) {
                err.println("failed conditions: " + failed);
                err.flush();
            }
        } else {
            lines.forEach(out::println);
            out.println("wrote " + files.stream().map(file -> file.toString().replace('\\', '/'))
                .collect(Collectors.joining(", ")));
            if (!met.isEmpty()) {
                out.println("failed conditions: " + failed);
            }
            out.flush();
        }
        return met.isEmpty() ? COMPARED : CONDITION_MET;
    }

    private static ModelSource source(final String argument) {
        final Path path = Path.of(argument);
        return Files.isDirectory(path) ? new ModelSource.DirectorySource(path) : new ModelSource.FileSource(path);
    }

    private static List<String> workspaceLines(final WorkspaceDiff diff) {
        final int width = Math.max(6, diff.applications().stream().mapToInt(app -> app.name().length()).max()
            .orElse(0));
        final List<String> lines = new ArrayList<>();
        for (final ApplicationDiff application : diff.applications()) {
            lines.add(pad(application.name(), width) + "  " + switch (application.state()) {
                case COMPARED -> describe(application.diff());
                case ADDED -> "added";
                case REMOVED -> "removed";
                case NOT_COMPARABLE -> "not comparable (" + application.reason() + ")";
            });
        }
        final SystemDiff system = diff.system();
        lines.add(pad("system", width) + "  " + (system == null ? "not compared (" + diff.systemSkippedReason() + ")"
            : system.empty() ? "no change" : changes(system.total()) + ", " + system.addedRelations()
                + " connection(s) added"));
        return lines;
    }

    private static String line(final String name, final ModelDiff diff) {
        return name + "  " + describe(diff);
    }

    private static String describe(final ModelDiff diff) {
        return diff.empty() ? "no change" : changes(diff.summary().total());
    }

    private static String changes(final int count) {
        return count == 1 ? "1 change" : count + " changes";
    }

    private static String pad(final String text, final int width) {
        return text + " ".repeat(Math.max(0, width - text.length()));
    }

    /**
     * Converts a name of a condition.
     */
    static final class ConditionConverter implements ITypeConverter<DiffCondition> {

        /**
         * {@inheritDoc}.
         */
        @Override
        public DiffCondition convert(final String value) {
            try {
                return DiffCondition.parse(value);
            } catch (final IllegalArgumentException e) {
                throw new TypeConversionException(e.getMessage());
            }
        }
    }

    /**
     * Accepts {@code en} and {@code de}.
     */
    static final class LanguageConverter implements ITypeConverter<String> {

        /**
         * {@inheritDoc}.
         */
        @Override
        public String convert(final String value) {
            final String language = value.strip().toLowerCase(Locale.ROOT);
            if (!"en".equals(language) && !"de".equals(language)) {
                throw new TypeConversionException("unknown language '" + value + "'; allowed: en, de");
            }
            return language;
        }
    }
}
