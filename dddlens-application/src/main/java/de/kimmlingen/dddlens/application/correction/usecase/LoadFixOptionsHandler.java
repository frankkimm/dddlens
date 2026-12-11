package de.kimmlingen.dddlens.application.correction.usecase;

import de.kimmlingen.dddlens.application.correction.port.in.LoadFixOptionsUseCase;
import de.kimmlingen.dddlens.application.correction.service.CorrectionService;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import java.util.Objects;

/**
 * Loads the options to correct a type.
 */
public class LoadFixOptionsHandler implements LoadFixOptionsUseCase {

    private final CorrectionService corrections;

    /**
     * Creates the handler.
     *
     * @param corrections corrections of single types
     */
    public LoadFixOptionsHandler(final CorrectionService corrections) {
        this.corrections = Objects.requireNonNull(corrections, "corrections");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public View.FixOptions execute(final String application, final String type) {
        return corrections.options(application, type);
    }
}
