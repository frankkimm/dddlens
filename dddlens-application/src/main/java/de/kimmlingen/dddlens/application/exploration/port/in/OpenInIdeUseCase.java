package de.kimmlingen.dddlens.application.exploration.port.in;

import de.kimmlingen.dddlens.application.exploration.model.Ide;
import de.kimmlingen.dddlens.domain.source.SourceLocation;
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
     * The type or the file of a copy of the deliveries to open, and where.
     *
     * @param application name of the application; empty for a file
     * @param type        identifier of the type; empty for a file
     * @param ide         the environment
     * @param file        the place in a copy of a repository of the deliveries; {@code null} for a type
     */
    record Command(String application, String type, Ide ide, SourceLocation file) {

        /**
         * Validates the components.
         *
         * @param application {@code null} becomes empty; required without a file
         * @param type        {@code null} becomes empty; required without a file
         * @param ide         not {@code null}
         * @param file        the file or {@code null}
         */
        public Command {
            Objects.requireNonNull(ide, "ide");
            if (file == null) {
                Objects.requireNonNull(application, "application");
                Objects.requireNonNull(type, "type");
            }
            application = application == null ? "" : application;
            type = type == null ? "" : type;
        }

        /**
         * Opens a type.
         *
         * @param application name of the application
         * @param type        identifier of the type
         * @param ide         the environment
         */
        public Command(final String application, final String type, final Ide ide) {
            this(application, type, ide, null);
        }

        /**
         * Opens a file of a copy of the deliveries.
         *
         * @param file the place
         * @param ide  the environment
         * @return the command
         */
        public static Command file(final SourceLocation file, final Ide ide) {
            return new Command("", "", ide, Objects.requireNonNull(file, "file"));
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
