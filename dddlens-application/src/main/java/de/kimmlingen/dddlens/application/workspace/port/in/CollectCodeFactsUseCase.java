package de.kimmlingen.dddlens.application.workspace.port.in;

import de.kimmlingen.dddlens.domain.model.CodeFacts;

/**
 * Collects the key figures of the code of a project while it is read, so that a goal inside a Maven build shows them
 * like a run of a workspace.
 */
public interface CollectCodeFactsUseCase {

    /**
     * Collects the figures from the source folders of the analysed modules.
     *
     * @param command the analysed modules
     * @return the figures
     */
    CodeFacts execute(CollectCodeFactsCommand command);
}
