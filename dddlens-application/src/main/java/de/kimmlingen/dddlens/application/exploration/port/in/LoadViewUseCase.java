package de.kimmlingen.dddlens.application.exploration.port.in;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.ViewQuery;

/**
 * Loads a view of the open workspace from the outputs of its last runs, without running anything.
 */
public interface LoadViewUseCase {

    /**
     * Loads a view.
     *
     * @param query which view
     * @return the view
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} if the application or element does
     *                          not exist, with {@link DddlensException#INVALID_WORKSPACE} if no workspace is open
     */
    View execute(ViewQuery query);
}
