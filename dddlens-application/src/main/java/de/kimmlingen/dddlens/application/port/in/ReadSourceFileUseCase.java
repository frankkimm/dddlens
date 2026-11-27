package de.kimmlingen.dddlens.application.port.in;

import de.kimmlingen.dddlens.application.error.DddlensException;
import java.util.Objects;

/**
 * Reads the source file of a type of the open workspace, for showing it read-only.
 */
public interface ReadSourceFileUseCase {

    /**
     * Reads the source of a type.
     *
     * @param application name of the application
     * @param type        qualified name of the type
     * @return the source
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} if the application, the type or its
     *                          source is unknown
     */
    Source execute(String application, String type);

    /**
     * The source of a type.
     *
     * @param path path of the file
     * @param text content
     */
    record Source(String path, String text) {

        /**
         * Validates the components.
         *
         * @param path not {@code null}
         * @param text not {@code null}
         */
        public Source {
            Objects.requireNonNull(path, "path");
            Objects.requireNonNull(text, "text");
        }
    }
}
