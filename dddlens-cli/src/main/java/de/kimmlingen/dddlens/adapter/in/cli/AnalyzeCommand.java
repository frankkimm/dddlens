package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.analysis.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeWorkspaceCommand;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeWorkspaceUseCase;
import de.kimmlingen.dddlens.application.analysis.port.in.WorkspaceAnalysisResult;
import de.kimmlingen.dddlens.application.analysis.port.in.WorkspaceAnalysisResult.ApplicationAnalysis;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.domain.deployment.DeploymentSettings;
import de.kimmlingen.dddlens.domain.workspace.ApiSource;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

/**
 * Command {@code dddlens analyze}: proposes the configurations of the applications of a workspace file. A
 * configuration that exists stays unchanged; the proposal then goes next to the report.
 *
 * <p>Exit codes: {@code 0} all analysed completely, {@code 1} at least one application failed, {@code 2} invalid
 * input, {@code 3} none failed but at least one partial proposal. {@code 1} takes precedence over {@code 3}.
 */
@Command(name = "analyze", mixinStandardHelpOptions = true,
    description = "Proposes the configurations of the applications of a workspace file.")
public class AnalyzeCommand implements Callable<Integer>, UsesPlugins {

    @Mixin
    private PluginOptions pluginOptions = new PluginOptions();

    /** Exit code: no application failed, at least one got a partial proposal. */
    public static final int PARTIAL = 3;

    private final Supplier<AnalyzeWorkspaceUseCase> analyzeWorkspace;

    @Spec
    private CommandSpec spec;

    @Parameters(index = "0", arity = "0..1", paramLabel = "<workspace-file>",
        description = "Workspace file; default: ./" + RunCommand.DEFAULT_WORKSPACE)
    private Path workspaceFile;

    @Parameters(index = "1..*", arity = "0..*", paramLabel = "<application>",
        description = "Only these applications; default: all.")
    private List<String> applications;

    @Option(names = "--profile", paramLabel = "<name>",
        description = "Architecture profile: hexagonal, hexagonal-application or layered; default: recognised.")
    private String profile;

    @Option(names = "--base-package", paramLabel = "<package>",
        description = "Base package; only with one application; default: recognised.")
    private String basePackage;

    @Option(names = "--language", paramLabel = "<en|de>", description = "Language of report and comments; default:"
        + " en.")
    private String language;

    @Option(names = "--no-build", description = "Run no build commands; analyse the existing artifacts.")
    private boolean noBuild;

    @Option(names = "--build-timeout", paramLabel = "<duration>", converter = RunCommand.TimeoutConverter.class,
        description = "Time limit of builds without their own, e.g. 90s, 20m, 1h; default: 30m.")
    private Duration buildTimeout;

    @Option(names = {"-v", "--verbose"}, description = "Pass the output of the builds on line by line.")
    private boolean verbose;

    @Option(names = "--local-repository", paramLabel = "<directory>",
        description = "Other local Maven repository.")
    private Path localRepository;

    @Option(names = "--settings", paramLabel = "<file>", description = "Other Maven settings file.")
    private Path settings;

    @Option(names = "--source", paramLabel = "<auto|classes|sources>", converter = RunCommand.SourceConverter.class,
        description = "Read classes or sources for all applications; default: as in the workspace file (auto).")
    private SourceSelection source;

    @Option(names = "--checkouts", paramLabel = "<directory>",
        description = "Folder for fetched repositories; default: .dddlens/repositories next to the workspace file.")
    private Path checkouts;

    @Option(names = "--no-fetch", description = "Fetch no repositories; use existing copies only.")
    private boolean noFetch;

    /**
     * Creates the command.
     *
     * @param analyzeWorkspace the use case, wired on first use
     */
    public AnalyzeCommand(final Supplier<AnalyzeWorkspaceUseCase> analyzeWorkspace) {
        this.analyzeWorkspace = Objects.requireNonNull(analyzeWorkspace, "analyzeWorkspace");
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
     * Analyses the workspace and prints a summary.
     *
     * @return the exit code
     */
    @Override
    public Integer call() {
        final PrintWriter out = spec.commandLine().getOut();
        final PrintWriter err = spec.commandLine().getErr();
        if (language != null && !List.of("en", "de").contains(language.toLowerCase(Locale.ROOT))) {
            err.println("Unknown language '" + language + "'; use en or de.");
            return RunCommand.INVALID_INPUT;
        }
        final Path file = (workspaceFile == null ? Path.of(RunCommand.DEFAULT_WORKSPACE) : workspaceFile)
            .toAbsolutePath().normalize();
        out.println("dddlens - analysis of workspace " + file);
        out.flush();
        final WorkspaceAnalysisResult result;
        try {
            result = analyzeWorkspace.get().execute(new AnalyzeWorkspaceCommand(file,
                applications == null ? null : new LinkedHashSet<>(applications), new RunOptions(noBuild, verbose,
                    buildTimeout, new RepositorySettings(localRepository, settings), source, checkouts, !noFetch),
                new AnalysisOptions(profile, basePackage, language), new ConsoleProgress(out, file.getParent())));
        } catch (final DddlensException e) {
            err.println(e.getMessage());
            return DddlensException.INVALID_WORKSPACE.equals(e.code())
                || DddlensException.INVALID_INPUT.equals(e.code()) ? RunCommand.INVALID_INPUT : RunCommand.FAILED;
        }
        summary(out, result, file.getParent());
        return exitCode(result);
    }

    /**
     * Exit code of an analysis: failures before invalid input before partial proposals.
     *
     * @param result the result
     * @return {@code 1}, {@code 2}, {@code 3} or {@code 0}
     */
    static int exitCode(final WorkspaceAnalysisResult result) {
        if (result.failed()) {
            return RunCommand.FAILED;
        }
        if (result.invalidInput()) {
            return RunCommand.INVALID_INPUT;
        }
        return result.partial() ? PARTIAL : RunCommand.SUCCESSFUL;
    }

    private static void summary(final PrintWriter out, final WorkspaceAnalysisResult result, final Path directory) {
        final int width = result.applications().stream().mapToInt(app -> app.name().length()).max().orElse(0);
        out.println();
        out.println("Summary");
        for (final ApplicationAnalysis application : result.applications()) {
            out.println("  " + pad(application.name(), width) + "  " + describe(application, directory));
        }
        frontends(out, result.frontends());
        contracts(out, result.contracts());
        deployments(out, result.deployments());
        out.flush();
    }

    /**
     * The found definitions of deliveries and charts as the section {@code deployments} of the workspace file.
     */
    static void deployments(final PrintWriter out, final List<DeploymentSettings.Source> sources) {
        if (sources.isEmpty()) {
            return;
        }
        out.println();
        out.println("Deliveries found in the projects - proposed section:");
        out.println("deployments:");
        out.println("  sources:");
        for (final DeploymentSettings.Source source : sources) {
            out.println("    - repository: " + source.repository());
            out.println("      ref: " + source.ref());
            if (!source.paths().isEmpty()) {
                out.println("      paths: [" + String.join(", ", source.paths()) + "]");
            }
            if (!source.charts().isEmpty()) {
                out.println("      charts:");
            }
            for (final DeploymentSettings.ChartSetting chart : source.charts()) {
                out.println("        - path: " + chart.path());
                out.println("          environments:");
                chart.environments().forEach(environment -> out.println("            - { name: "
                    + environment.name() + (environment.values().isEmpty() ? "" : ", values: ["
                        + String.join(", ", environment.values()) + "]") + " }"));
            }
        }
    }

    /**
     * The found AsyncAPI descriptions as entries {@code apis} to add to the applications of the workspace file.
     */
    static void contracts(final PrintWriter out, final List<WorkspaceAnalysisResult.ContractProposal> contracts) {
        if (contracts.isEmpty()) {
            return;
        }
        out.println();
        out.println("AsyncAPI descriptions not in the workspace file yet - proposed entries:");
        for (final WorkspaceAnalysisResult.ContractProposal contract : contracts) {
            out.println("  - name: " + contract.application());
            out.println("    apis:");
            contract.apis().forEach(api -> out.println("      - " + (api.kind() == ApiSource.Kind.ARTIFACT
                ? "{ artifact: " + api.location() + " }" : api.location())));
        }
    }

    /**
     * The found frontends as entries to add to the workspace file; a prefix without known application gets a
     * comment instead of the application.
     */
    static void frontends(final PrintWriter out, final List<WorkspaceAnalysisResult.FrontendProposal> frontends) {
        if (frontends.isEmpty()) {
            return;
        }
        out.println();
        out.println("Frontends not in the workspace file yet - proposed entries:");
        out.println("frontends:");
        for (final WorkspaceAnalysisResult.FrontendProposal frontend : frontends) {
            out.println("  - name: " + frontend.name() + "    # " + frontend.framework());
            out.println("    directory: " + frontend.directory());
            if (!frontend.apis().isEmpty()) {
                out.println("    apis:");
                frontend.apis().forEach(api -> out.println("      - " + api));
            }
            if (!frontend.prefixes().isEmpty()) {
                out.println("    prefixes:");
                for (final WorkspaceAnalysisResult.PrefixProposal prefix : frontend.prefixes()) {
                    out.println("      - { prefix: " + prefix.prefix()
                        + (prefix.application() == null ? "" : ", application: " + prefix.application())
                        + (prefix.rewrite() == null ? "" : ", rewrite: \"" + prefix.rewrite() + "\"") + " }"
                        + (prefix.application() == null ? "    # application unknown, target " + prefix.target() : ""));
                }
            }
        }
    }

    private static String describe(final ApplicationAnalysis application, final Path directory) {
        if (application.failure() != null) {
            return "failed     " + application.failure().stage().name().toLowerCase(Locale.ROOT) + ": "
                + ConsoleProgress.ascii(application.failure().message());
        }
        final var result = application.result();
        if (result.partial()) {
            return "partial    see " + relative(directory, result.report());
        }
        if (result.configurationWritten() != null) {
            return "complete   configuration written";
        }
        return "complete   proposal written" + (result.agreement() == null ? "" : ", agreement "
            + String.format(Locale.ROOT, "%.1f", result.agreement() * 100) + " %");
    }

    private static String relative(final Path directory, final Path file) {
        try {
            return directory.relativize(file).toString().replace('\\', '/');
        } catch (final IllegalArgumentException e) {
            return file.toString();
        }
    }

    private static String pad(final String text, final int width) {
        return text + " ".repeat(Math.max(0, width - text.length()));
    }
}
