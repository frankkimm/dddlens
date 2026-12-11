package de.kimmlingen.dddlens.application.analysis.usecase;

import de.kimmlingen.dddlens.application.analysis.port.in.AnalysisResult;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeApplicationCommand;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeApplicationUseCase;
import de.kimmlingen.dddlens.application.analysis.service.AnalysisService;
import java.util.Objects;

/**
 * Analyses one application with the shared analysis flow, e.g. for the Maven goal.
 */
public class AnalyzeApplicationHandler implements AnalyzeApplicationUseCase {

    private final AnalysisService analysis;

    /**
     * Creates the handler.
     *
     * @param analysis the shared analysis flow
     */
    public AnalyzeApplicationHandler(final AnalysisService analysis) {
        this.analysis = Objects.requireNonNull(analysis, "analysis");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public AnalysisResult execute(final AnalyzeApplicationCommand command) {
        final AnalysisService.Analysis result = analysis.analyze(command.input(), command.configFile(),
            command.analysisDirectory(), command.options());
        return result(result);
    }

    /**
     * Summarises an analysis of the shared flow as the result of the use case.
     *
     * @param analysis the analysis
     * @return the result
     */
    static AnalysisResult result(final AnalysisService.Analysis analysis) {
        final var proposal = analysis.outcome().proposal();
        final var comparison = analysis.outcome().comparison();
        final int open = proposal.open().size();
        return new AnalysisResult(proposal.status(), proposal.selectedProfile(), analysis.score(),
            analysis.configurationWritten(), analysis.proposalFile(), analysis.report(), analysis.export(),
            comparison == null ? null : comparison.agreement(), comparison == null ? 0
                : comparison.deviations().size(), proposal.scopeTypeCount(), proposal.scopeTypeCount() - open, open,
            analysis.outcome().existingProblem());
    }
}
