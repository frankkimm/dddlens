package de.kimmlingen.dddlens.application.correction.usecase;

import de.kimmlingen.dddlens.application.correction.port.in.LoadAccessOptionsUseCase;
import de.kimmlingen.dddlens.application.correction.service.AccessCorrectionService;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import java.util.Objects;

/**
 * Loads the port methods through which a use case reaches a table.
 */
public class LoadAccessOptionsHandler implements LoadAccessOptionsUseCase {

    private final AccessCorrectionService access;

    /**
     * Creates the handler.
     *
     * @param access setting the access of port methods to tables
     */
    public LoadAccessOptionsHandler(final AccessCorrectionService access) {
        this.access = Objects.requireNonNull(access, "access");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public View.AccessOptions execute(final String application, final String useCase, final String table) {
        return access.options(application, useCase, table);
    }
}
