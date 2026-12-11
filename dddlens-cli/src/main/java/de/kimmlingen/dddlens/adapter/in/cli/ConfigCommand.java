package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.correction.port.in.EffectiveConfigurationResult;
import de.kimmlingen.dddlens.application.correction.port.in.EffectiveConfigurationResult.EffectiveConfiguration;
import de.kimmlingen.dddlens.application.correction.port.in.ShowEffectiveConfigurationCommand;
import de.kimmlingen.dddlens.application.correction.port.in.ShowEffectiveConfigurationUseCase;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

/**
 * {@code dddlens config --effective}: shows the configuration a run of the applications of a workspace works with,
 * each entry with its origin (the file, a convention or the profile), the conventions with switch and effect and the
 * entries of the file a convention covers.
 */
@Command(name = "config", mixinStandardHelpOptions = true,
    description = "Show the effective configuration of the applications of a workspace file.")
public class ConfigCommand implements Callable<Integer> {

    private final Supplier<ShowEffectiveConfigurationUseCase> showEffective;

    @Spec
    private CommandSpec spec;

    @Option(names = "--effective", required = true,
        description = "The configuration of the run: file and conventions, each entry with its origin.")
    private boolean effective;

    @Parameters(index = "0", arity = "0..1", paramLabel = "<workspace-file>",
        description = "Workspace file; default: ./" + RunCommand.DEFAULT_WORKSPACE)
    private Path workspaceFile;

    @Parameters(index = "1..*", arity = "0..*", paramLabel = "<application>",
        description = "Only these applications; default: all.")
    private List<String> applications;

    @Option(names = "--format", paramLabel = "<yaml|json>", defaultValue = "yaml",
        description = "Output format; default: yaml.")
    private String format;

    @Option(names = "--no-build", description = "Run no build commands; use the existing artifacts.")
    private boolean noBuild;

    @Option(names = "--current",
        description = "Use the current state of the projects instead of the commit the workspace file fixes.")
    private boolean current;

    @Option(names = "--source", paramLabel = "<auto|classes|sources>", converter = RunCommand.SourceConverter.class,
        description = "Read classes or sources for all applications; default: as in the workspace file (auto).")
    private SourceSelection source;

    /**
     * Creates the command.
     *
     * @param showEffective use case that shows the effective configuration, created only when the command runs
     */
    public ConfigCommand(final Supplier<ShowEffectiveConfigurationUseCase> showEffective) {
        this.showEffective = Objects.requireNonNull(showEffective, "showEffective");
    }

    /**
     * Shows the effective configuration of every selected application.
     *
     * @return {@code 0} if every configuration was shown, {@code 1} if one could not be read, {@code 2} on invalid
     *     input
     */
    @Override
    public Integer call() {
        final PrintWriter out = spec.commandLine().getOut();
        final PrintWriter err = spec.commandLine().getErr();
        final String chosen = format.toLowerCase(Locale.ROOT);
        if (!List.of("yaml", "json").contains(chosen)) {
            err.println("Unknown format '" + format + "'; use yaml or json.");
            return RunCommand.INVALID_INPUT;
        }
        final Path file = (workspaceFile == null ? Path.of(RunCommand.DEFAULT_WORKSPACE) : workspaceFile)
            .toAbsolutePath().normalize();
        final EffectiveConfigurationResult result;
        try {
            result = showEffective.get().execute(new ShowEffectiveConfigurationCommand(file,
                applications == null ? null : new LinkedHashSet<>(applications),
                new RunOptions(noBuild, false, null, null, source, null, true, current)));
        } catch (final DddlensException e) {
            err.println(e.getMessage());
            return RunCommand.INVALID_INPUT;
        }
        int code = RunCommand.SUCCESSFUL;
        final List<String> objects = new ArrayList<>();
        for (final EffectiveConfiguration application : result.applications()) {
            if (application.failure() != null) {
                err.println(application.application() + ": " + application.failure().message());
                code = RunCommand.FAILED;
            } else if ("json".equals(chosen)) {
                objects.add(EffectiveConfigurationText.json(application));
            } else {
                EffectiveConfigurationText.yaml(application).forEach(out::println);
                out.println();
            }
        }
        if ("json".equals(chosen)) {
            out.println("[" + String.join(",", objects) + "]");
        }
        out.flush();
        err.flush();
        return code;
    }
}
