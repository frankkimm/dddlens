package de.kimmlingen.dddlens.application.correction.usecase;

import de.kimmlingen.dddlens.application.correction.model.CorrectionCommand;
import de.kimmlingen.dddlens.application.correction.port.in.CorrectAssignmentUseCase;
import de.kimmlingen.dddlens.application.correction.service.CorrectionService;
import de.kimmlingen.dddlens.application.exploration.model.view.CorrectionResult;
import java.util.Objects;

/**
 * Saves a correction in the configuration of the application.
 */
public class CorrectAssignmentHandler implements CorrectAssignmentUseCase {

    private final CorrectionService corrections;

    /**
     * Creates the handler.
     *
     * @param corrections corrections of single types
     */
    public CorrectAssignmentHandler(final CorrectionService corrections) {
        this.corrections = Objects.requireNonNull(corrections, "corrections");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public CorrectionResult execute(final CorrectionCommand command) {
        return corrections.save(command);
    }
}
