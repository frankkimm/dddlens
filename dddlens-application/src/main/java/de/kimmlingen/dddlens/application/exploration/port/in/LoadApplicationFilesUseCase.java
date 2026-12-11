package de.kimmlingen.dddlens.application.exploration.port.in;

import de.kimmlingen.dddlens.application.exploration.model.ApplicationFiles;
import java.nio.file.Path;

/**
 * Lists the files of an application to look at: its configuration, the workspace file and the JSON outputs of its
 * last run. Only these files can be read ({@link ReadApplicationFileUseCase}); no other path is reachable.
 */
public interface LoadApplicationFilesUseCase {

    /**
     * Lists the files.
     *
     * @param workspaceFile the workspace file
     * @param application   name of the application
     * @return the files
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *         {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_INPUT} for an unknown
     *         application
     */
    ApplicationFiles execute(Path workspaceFile, String application);
}
