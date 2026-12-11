package de.kimmlingen.dddlens.application.correction.usecase;

import de.kimmlingen.dddlens.application.correction.model.AccessCommand;
import de.kimmlingen.dddlens.application.correction.port.in.PreviewAccessUseCase;
import de.kimmlingen.dddlens.application.correction.service.AccessCorrectionService;
import de.kimmlingen.dddlens.application.exploration.model.view.CorrectionResult;
import java.util.Objects;

/**
 * Previews setting the access of a port method to a table.
 */
public class PreviewAccessHandler implements PreviewAccessUseCase {

    private final AccessCorrectionService access;

    /**
     * Creates the handler.
     *
     * @param access setting the access of port methods to tables
     */
    public PreviewAccessHandler(final AccessCorrectionService access) {
        this.access = Objects.requireNonNull(access, "access");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public CorrectionResult execute(final AccessCommand command) {
        return access.preview(command);
    }
}
