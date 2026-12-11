package de.kimmlingen.dddlens.application.correction.usecase;

import de.kimmlingen.dddlens.application.correction.model.CorrectionCommand;
import de.kimmlingen.dddlens.application.correction.port.in.PreviewCorrectionUseCase;
import de.kimmlingen.dddlens.application.correction.service.CorrectionService;
import de.kimmlingen.dddlens.application.exploration.model.view.CorrectionResult;
import java.util.Objects;

/**
 * Previews a correction.
 */
public class PreviewCorrectionHandler implements PreviewCorrectionUseCase {

    private final CorrectionService corrections;

    /**
     * Creates the handler.
     *
     * @param corrections corrections of single types
     */
    public PreviewCorrectionHandler(final CorrectionService corrections) {
        this.corrections = Objects.requireNonNull(corrections, "corrections");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public CorrectionResult execute(final CorrectionCommand command) {
        return corrections.preview(command);
    }
}
