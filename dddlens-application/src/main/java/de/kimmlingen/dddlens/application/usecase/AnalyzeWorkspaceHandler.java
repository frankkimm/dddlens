package de.kimmlingen.dddlens.application.usecase;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.port.in.AnalysisProgress;
import de.kimmlingen.dddlens.application.port.in.AnalysisResult;
import de.kimmlingen.dddlens.application.port.in.AnalyzeWorkspaceCommand;
import de.kimmlingen.dddlens.application.port.in.AnalyzeWorkspaceUseCase;
import de.kimmlingen.dddlens.application.port.in.WorkspaceAnalysisResult;
import de.kimmlingen.dddlens.application.port.in.WorkspaceAnalysisResult.ApplicationAnalysis;
import de.kimmlingen.dddlens.application.port.in.WorkspaceProgress.Step;
import de.kimmlingen.dddlens.application.service.AnalysisService;
import de.kimmlingen.dddlens.application.service.WorkspacePreparationService;
import de.kimmlingen.dddlens.application.service.WorkspacePreparationService.Preparation;
import de.kimmlingen.dddlens.application.service.WorkspacePreparationService.PreparationProgress;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ApplicationFailure;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Analyses the applications of a workspace: prepares each one like a workspace run (build, resolution) and proposes
 * its configuration with the shared analysis flow. The configuration goes where the workspace file names it, the
 * report into the folder {@code analysis} of the output directory of the application.
 */
public class AnalyzeWorkspaceHandler implements AnalyzeWorkspaceUseCase {

    /** Folder of the analysis in the output directory of an application. */
    public static final String ANALYSIS_FOLDER = "analysis";

    private final WorkspacePreparationService preparation;
    private final AnalysisService analysis;

    /**
     * Creates the handler.
     *
     * @param preparation loading of the workspace, build and resolution of an application
     * @param analysis    the shared analysis flow
     */
    public AnalyzeWorkspaceHandler(final WorkspacePreparationService preparation, final AnalysisService analysis) {
        this.preparation = Objects.requireNonNull(preparation, "preparation");
        this.analysis = Objects.requireNonNull(analysis, "analysis");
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
        for (final Application application : workspace.applications()) {
            progress.applicationStarted(application.name());
            final ApplicationAnalysis result = analyse(application, workspace.checkouts(), command, progress);
            if (result.failure() == null) {
                progress.applicationAnalysed(application.name(), result.result());
            } else {
                progress.applicationFailed(application.name(), result.failure());
            }
            results.add(result);
        }
        return new WorkspaceAnalysisResult(workspace.file(), results);
    }

    private ApplicationAnalysis analyse(final Application application, final Path checkouts,
            final AnalyzeWorkspaceCommand command, final AnalysisProgress progress) {
        try (Preparation prepared = preparation.prepare(application, checkouts, command.runOptions(),
                preparing(progress))) {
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
