package de.kimmlingen.dddlens.application.usecase;

import de.kimmlingen.dddlens.application.model.AccessCommand;
import de.kimmlingen.dddlens.application.model.view.CorrectionResult;
import de.kimmlingen.dddlens.application.port.in.SetAccessUseCase;
import de.kimmlingen.dddlens.application.service.AccessCorrectionService;
import java.util.Objects;

/**
 * Saves the access of a port method to a table.
 */
public class SetAccessHandler implements SetAccessUseCase {

    private final AccessCorrectionService access;

    /**
     * Creates the handler.
     *
     * @param access setting the access of port methods to tables
     */
    public SetAccessHandler(final AccessCorrectionService access) {
        this.access = Objects.requireNonNull(access, "access");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public CorrectionResult execute(final AccessCommand command) {
        return access.save(command);
    }
}
