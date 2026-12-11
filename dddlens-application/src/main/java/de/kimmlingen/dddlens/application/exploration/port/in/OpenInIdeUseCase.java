package de.kimmlingen.dddlens.application.exploration.port.in;

import de.kimmlingen.dddlens.application.exploration.model.Ide;
import java.util.Objects;

/**
 * Opens the source file of a type in a development environment on this computer, at the line of its declaration.
 */
public interface OpenInIdeUseCase {

    /**
     * Opens the source file.
     *
     * @param command the type and the environment
     * @return what was opened, or why nothing was
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *         {@link de.kimmlingen.dddlens.application.error.DddlensException#UNKNOWN_REFERENCE} if the type or its
     *         source is unknown
     */
    Result execute(Command command);

    /**
     * The type to open and where.
     *
     * @param application name of the application
     * @param type        identifier of the type
     * @param ide         the environment
     */
    record Command(String application, String type, Ide ide) {

        /**
         * Validates the components.
         *
         * @param application not {@code null}
         * @param type        not {@code null}
         * @param ide         not {@code null}
         */
        public Command {
            Objects.requireNonNull(application, "application");
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(ide, "ide");
        }
    }

    /**
     * What was opened.
     *
     * @param opened  {@code true} if the program was started
     * @param program the program; {@code null} if none was found
     * @param file    the source file
     * @param line    the line of the declaration, from 1
     */
    record Result(boolean opened, String program, String file, int line) {
    }
}
