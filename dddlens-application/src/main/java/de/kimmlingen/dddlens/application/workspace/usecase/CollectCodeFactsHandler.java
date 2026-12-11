package de.kimmlingen.dddlens.application.workspace.usecase;

import de.kimmlingen.dddlens.application.workspace.port.in.CollectCodeFactsCommand;
import de.kimmlingen.dddlens.application.workspace.port.in.CollectCodeFactsUseCase;
import de.kimmlingen.dddlens.application.workspace.service.ProjectInputService;
import de.kimmlingen.dddlens.domain.model.CodeFacts;

/**
 * Collects the key figures of the code the same way a run of a workspace does.
 */
public class CollectCodeFactsHandler implements CollectCodeFactsUseCase {

    /** {@inheritDoc}. */
    @Override
    public CodeFacts execute(final CollectCodeFactsCommand command) {
        return ProjectInputService.code(command.analysed());
    }
}
