package de.kimmlingen.dddlens.application.exploration.port.in;

import de.kimmlingen.dddlens.application.error.DddlensException;
import java.util.Objects;

/**
 * Reads the source file of a type of the open workspace, or of a component or service of a frontend, for showing it
 * read-only.
 */
public interface ReadSourceFileUseCase {

    /**
     * Reads the source of a type, or of a component or service when the application is a frontend.
     *
     * @param application name of the application or of the frontend
     * @param type        qualified name of the type, or the class name of the component or service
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
     * @param line the line of the declaration, from 1
     */
    record Source(String path, String text, int line) {

        /**
         * Validates the components.
         *
         * @param path not {@code null}
         * @param text not {@code null}
         * @param line at least 1
         */
        public Source {
            Objects.requireNonNull(path, "path");
            Objects.requireNonNull(text, "text");
            if (line < 1) {
                throw new IllegalArgumentException("line must be at least 1");
            }
        }
    }
}
