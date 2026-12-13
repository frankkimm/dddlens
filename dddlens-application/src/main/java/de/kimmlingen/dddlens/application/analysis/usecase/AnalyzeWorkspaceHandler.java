package de.kimmlingen.dddlens.application.analysis.usecase;

import de.kimmlingen.dddlens.application.analysis.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalysisProgress;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalysisResult;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeWorkspaceCommand;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeWorkspaceUseCase;
import de.kimmlingen.dddlens.application.analysis.port.in.WorkspaceAnalysisResult;
import de.kimmlingen.dddlens.application.analysis.port.in.WorkspaceAnalysisResult.ApplicationAnalysis;
import de.kimmlingen.dddlens.application.analysis.service.AnalysisService;
import de.kimmlingen.dddlens.application.analysis.service.ContractDiscoveryService;
import de.kimmlingen.dddlens.application.deployment.service.DeploymentDiscoveryService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.frontend.port.out.FrontendFolderPort;
import de.kimmlingen.dddlens.application.workspace.port.in.WorkspaceProgress.Step;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService.Preparation;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService.PreparationProgress;
import de.kimmlingen.dddlens.domain.frontend.FrontendDetection;
import de.kimmlingen.dddlens.domain.workspace.ApiSource;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ApplicationFailure;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Analyses the applications of a workspace: prepares each one like a workspace run (build, resolution) and proposes
 * its configuration with the shared analysis flow. The configuration goes where the workspace file names it, the
 * report into the folder {@code analysis} of the output directory of the application. Frontends found in the folders
 * of the applications and of the workspace file that the workspace does not name yet come back with a proposed entry.
 */
public class AnalyzeWorkspaceHandler implements AnalyzeWorkspaceUseCase {

    /** Folder of the analysis in the output directory of an application. */
    public static final String ANALYSIS_FOLDER = "analysis";

    private final WorkspacePreparationService preparation;
    private final AnalysisService analysis;
    private final FrontendFolderPort frontendFolders;
    private final ContractDiscoveryService contracts;
    private final DeploymentDiscoveryService deployments;

    /**
     * Creates the handler without looking for frontends.
     *
     * @param preparation loading of the workspace, build and resolution of an application
     * @param analysis    the shared analysis flow
     */
    public AnalyzeWorkspaceHandler(final WorkspacePreparationService preparation, final AnalysisService analysis) {
        this.preparation = Objects.requireNonNull(preparation, "preparation");
        this.analysis = Objects.requireNonNull(analysis, "analysis");
        this.frontendFolders = null;
        this.contracts = null;
        this.deployments = null;
    }

    /**
     * Creates the handler that also proposes descriptions of interfaces.
     *
     * @param preparation     loading of the workspace, build and resolution of an application
     * @param analysis        the shared analysis flow
     * @param frontendFolders looking at frontends and the ports of backends; {@code null} for none
     * @param contracts       finding AsyncAPI descriptions in projects and dependencies; {@code null} for none
     */
    public AnalyzeWorkspaceHandler(final WorkspacePreparationService preparation, final AnalysisService analysis,
            final FrontendFolderPort frontendFolders, final ContractDiscoveryService contracts) {
        this.preparation = Objects.requireNonNull(preparation, "preparation");
        this.analysis = Objects.requireNonNull(analysis, "analysis");
        this.frontendFolders = frontendFolders;
        this.contracts = contracts;
        this.deployments = null;
    }

    /**
     * Creates the handler that also proposes descriptions of interfaces and the sources of deliveries.
     *
     * @param preparation     loading of the workspace, build and resolution of an application
     * @param analysis        the shared analysis flow
     * @param frontendFolders looking at frontends and the ports of backends; {@code null} for none
     * @param contracts       finding AsyncAPI descriptions in projects and dependencies; {@code null} for none
     * @param deployments     finding definitions of deliveries and charts in the projects; {@code null} for none
     */
    public AnalyzeWorkspaceHandler(final WorkspacePreparationService preparation, final AnalysisService analysis,
            final FrontendFolderPort frontendFolders, final ContractDiscoveryService contracts,
            final DeploymentDiscoveryService deployments) {
        this.preparation = Objects.requireNonNull(preparation, "preparation");
        this.analysis = Objects.requireNonNull(analysis, "analysis");
        this.frontendFolders = frontendFolders;
        this.contracts = contracts;
        this.deployments = deployments;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public WorkspaceAnalysisResult execute(final AnalyzeWorkspaceCommand command) {
        final String profile = command.options().profile();
        if (profile != null && !analysis.profileNames().contains(profile)) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "Unknown architecture profile '" + profile
                + "'; available: " + String.join(", ", analysis.profileNames()) + ".");
        }
        final Workspace workspace = preparation.select(preparation.load(command.workspaceFile()),
            command.applications());
        if (command.options().basePackage() != null && workspace.applications().size() > 1) {
            throw new DddlensException(DddlensException.INVALID_INPUT,
                "A base package can be given for one application only; select one application.");
        }
        final AnalysisProgress progress = command.progress();
        final List<ApplicationAnalysis> results = new ArrayList<>();
        final List<WorkspaceAnalysisResult.ContractProposal> proposals = new ArrayList<>();
        for (final Application application : workspace.applications()) {
            progress.applicationStarted(application.name());
            final ApplicationAnalysis result = analyse(workspace, application, command, progress, proposals);
            if (result.failure() == null) {
                progress.applicationAnalysed(application.name(), result.result());
            } else {
                progress.applicationFailed(application.name(), result.failure());
            }
            results.add(result);
        }
        return new WorkspaceAnalysisResult(workspace.file(), results, frontends(workspace), proposals,
            deployments == null ? List.of() : deployments.propose(workspace));
    }

    /**
     * Finds the frontends in the folders of the analysed applications and of the workspace file that the workspace
     * does not name yet, and proposes their entries like the wizard: the descriptions of interfaces from the scripts,
     * the prefixes from the proxy configuration, given to the application whose HTTP port their target names.
     */
    private List<WorkspaceAnalysisResult.FrontendProposal> frontends(final Workspace workspace) {
        if (frontendFolders == null) {
            return List.of();
        }
        final Set<Path> roots = new LinkedHashSet<>();
        roots.add(workspace.directory().toAbsolutePath().normalize());
        final Map<String, Integer> ports = new LinkedHashMap<>();
        for (final Application application : workspace.applications()) {
            workspace.projectDirectory(application).ifPresent(directory -> {
                roots.add(directory.toAbsolutePath().normalize());
                frontendFolders.httpPort(directory).ifPresent(port -> ports.put(application.name(), port));
            });
        }
        final Set<Path> known = new LinkedHashSet<>();
        workspace.frontends().forEach(frontend -> known.add(frontend.directory().toAbsolutePath().normalize()));
        final Set<Path> found = new TreeSet<>();
        roots.forEach(root -> frontendFolders.frontendFolders(root).forEach(folder -> found.add(
            folder.toAbsolutePath().normalize())));
        final FrontendDetection detection = new FrontendDetection();
        final List<WorkspaceAnalysisResult.FrontendProposal> proposals = new ArrayList<>();
        for (final Path folder : found) {
            if (known.contains(folder)) {
                continue;
            }
            frontendFolders.frontend(folder).map(read -> detection.propose(read, ports)).ifPresent(proposal ->
                proposals.add(new WorkspaceAnalysisResult.FrontendProposal(folder.getFileName().toString(),
                    relative(workspace.directory(), folder), proposal.framework(), proposal.apis(),
                    proposal.prefixes().stream().map(prefix -> new WorkspaceAnalysisResult.PrefixProposal(
                        prefix.prefix(), prefix.application(), prefix.rewrite(), prefix.target())).toList())));
        }
        return proposals;
    }

    /** The folder relative to the folder of the workspace file, with forward slashes. */
    private static String relative(final Path base, final Path folder) {
        return base.toAbsolutePath().normalize().relativize(folder).toString().replace('\\', '/');
    }

    private ApplicationAnalysis analyse(final Workspace workspace, final Application application,
            final AnalyzeWorkspaceCommand command, final AnalysisProgress progress,
            final List<WorkspaceAnalysisResult.ContractProposal> proposals) {
        try (Preparation prepared = preparation.prepare(application, workspace.checkouts(), command.runOptions(),
                preparing(progress))) {
            if (contracts != null && !prepared.failed()) {
                final List<ApiSource> found = contracts.propose(workspace, application.name(),
                    workspace.projectDirectory(application).orElse(null), prepared.input().classpath());
                if (!found.isEmpty()) {
                    proposals.add(new WorkspaceAnalysisResult.ContractProposal(application.name(), found));
                }
            }
            return analyse(application, prepared, command, progress);
        }
    }

    private ApplicationAnalysis analyse(final Application application, final Preparation prepared,
            final AnalyzeWorkspaceCommand command,
            final AnalysisProgress progress) {
        final Path output = application.output().directory();
        if (prepared.failed()) {
            return new ApplicationAnalysis(application.name(), output, null, prepared.failure(), false);
        }
        progress.stepStarted(application.name(), Step.ANALYSIS);
        try {
            // A base package given on the command line wins over the one the workspace file names for the
            // application; without either the analysis determines it.
            final AnalysisOptions options = command.options().basePackage() == null
                && application.basePackage() != null ? command.options().withBasePackage(application.basePackage())
                    : command.options();
            final AnalysisService.Analysis analysed = analysis.analyze(prepared.input(), application.configFile(),
                output.resolve(ANALYSIS_FOLDER), options);
            return new ApplicationAnalysis(application.name(), output, result(analysed), null, false);
        } catch (final DddlensException e) {
            final ApplicationFailure failure = WorkspacePreparationService.failure(
                DddlensException.INVALID_INPUT.equals(e.code()) || DddlensException.INVALID_CONFIGURATION.equals(
                    e.code()) ? FailureStage.CONFIGURATION : FailureStage.GENERATION, e);
            return new ApplicationAnalysis(application.name(), output, null, failure,
                DddlensException.INVALID_INPUT.equals(e.code()));
        } catch (final RuntimeException e) {
            return new ApplicationAnalysis(application.name(), output, null,
                WorkspacePreparationService.failure(FailureStage.GENERATION, e), false);
        }
    }

    /**
     * Summarises an analysis of the shared flow as the result of one application; a use case does not call
     * another, so the summary stands here as well as in the handler for one application.
     */
    private static AnalysisResult result(final AnalysisService.Analysis analysis) {
        final var proposal = analysis.outcome().proposal();
        final var comparison = analysis.outcome().comparison();
        final int open = proposal.open().size();
        return new AnalysisResult(proposal.status(), proposal.selectedProfile(), analysis.score(),
            analysis.configurationWritten(), analysis.proposalFile(), analysis.report(), analysis.export(),
            comparison == null ? null : comparison.agreement(), comparison == null ? 0
                : comparison.deviations().size(), proposal.scopeTypeCount(), proposal.scopeTypeCount() - open, open,
            analysis.outcome().existingProblem());
    }

    /**
     * Passes the progress of build and resolution on as steps of the analysis.
     */
    private static PreparationProgress preparing(final AnalysisProgress progress) {
        return PreparationProgress.of(application -> progress.stepStarted(application, Step.BUILD),
            progress::buildActivity, progress::buildOutputLine, progress::buildFinished,
            application -> progress.stepStarted(application, Step.RESOLUTION));
    }
}
