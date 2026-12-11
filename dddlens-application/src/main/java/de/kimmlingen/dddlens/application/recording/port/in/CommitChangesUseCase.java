package de.kimmlingen.dddlens.application.recording.port.in;

import de.kimmlingen.dddlens.application.exploration.model.view.RecordResult;

/**
 * Commits the uncommitted changes of the configuration of an application in its repository, without a run.
 */
public interface CommitChangesUseCase {

    /**
     * Commits the changes.
     *
     * @param application name of the application
     * @param fingerprint fingerprint of the file the user saw
     * @param message     message of the user; {@code null} or blank for the default
     * @return the commit or why there is none
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#FILE_CHANGED} if the file changed since
     */
    RecordResult execute(String application, String fingerprint, String message);
}
