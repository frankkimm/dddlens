package de.kimmlingen.dddlens.application.exploration.port.in;

import de.kimmlingen.dddlens.application.exploration.model.ApplicationFiles;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Reads one of the files of an application that {@link LoadApplicationFilesUseCase} lists, by its name in that list.
 */
public interface ReadApplicationFileUseCase {

    /**
     * Reads the file.
     *
     * @param query workspace, application and name of the file as listed
     * @return the file with its content
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *         {@link de.kimmlingen.dddlens.application.error.DddlensException#UNKNOWN_REFERENCE} for a name that is
     *         not listed or a file that is missing
     */
    ApplicationFiles.Content execute(ReadFileQuery query);

    /**
     * Which file to read.
     *
     * @param workspaceFile the workspace file
     * @param application   name of the application
     * @param name          name of the file as listed
     */
    record ReadFileQuery(Path workspaceFile, String application, String name) {

        /**
         * Validates the components.
         *
         * @param workspaceFile not {@code null}
         * @param application   not {@code null}
         * @param name          not {@code null}
         */
        public ReadFileQuery {
            Objects.requireNonNull(workspaceFile, "workspaceFile");
            Objects.requireNonNull(application, "application");
            Objects.requireNonNull(name, "name");
        }
    }
}
