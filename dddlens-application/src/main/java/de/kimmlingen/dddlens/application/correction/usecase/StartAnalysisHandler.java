package de.kimmlingen.dddlens.application.correction.usecase;

import de.kimmlingen.dddlens.application.correction.port.in.StartAnalysisUseCase;
import de.kimmlingen.dddlens.application.correction.service.AnalysisViewService;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import java.util.Objects;

/**
 * Analyses an application for the web UI.
 */
public class StartAnalysisHandler implements StartAnalysisUseCase {

    private final AnalysisViewService analyses;

    /**
     * Creates the handler.
     *
     * @param analyses analyses of the session
     */
    public StartAnalysisHandler(final AnalysisViewService analyses) {
        this.analyses = Objects.requireNonNull(analyses, "analyses");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public View.Analysis execute(final String application) {
        return analyses.run(application);
    }
}
