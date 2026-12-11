package de.kimmlingen.dddlens.application.correction.usecase;

import de.kimmlingen.dddlens.application.correction.port.in.LoadAnalysisViewUseCase;
import de.kimmlingen.dddlens.application.correction.service.AnalysisViewService;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import java.util.Objects;

/**
 * Loads the result of the last analysis of an application.
 */
public class LoadAnalysisViewHandler implements LoadAnalysisViewUseCase {

    private final AnalysisViewService analyses;

    /**
     * Creates the handler.
     *
     * @param analyses analyses of the session
     */
    public LoadAnalysisViewHandler(final AnalysisViewService analyses) {
        this.analyses = Objects.requireNonNull(analyses, "analyses");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public View.Analysis execute(final String application) {
        return analyses.view(application);
    }
}
