package de.kimmlingen.dddlens.application.recording.port.in;

import de.kimmlingen.dddlens.application.exploration.model.view.View;

/**
 * Discards the uncommitted changes of the configuration of an application.
 */
public interface DiscardChangesUseCase {

    /**
     * Discards the changes.
     *
     * @param application name of the application
     * @param fingerprint fingerprint of the file the user saw
     * @return the changes afterwards
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#FILE_CHANGED} if the file changed since
     */
    View.PendingChanges execute(String application, String fingerprint);
}
