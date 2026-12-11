package de.kimmlingen.dddlens.application.wizard.port.in;

import de.kimmlingen.dddlens.application.wizard.model.PathKind;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/**
 * Lets the person at the computer choose a folder or a YAML file in the dialog of the operating system, e.g. the
 * workspace file or a project directory.
 */
public interface ChoosePathUseCase {

    /**
     * Opens the dialog and waits until it closes.
     *
     * @param query what to choose and where to start
     * @return the chosen path; empty if cancelled or not available
     */
    Optional<Path> execute(ChoosePathQuery query);

    /**
     * What to choose.
     *
     * @param kind  folder or YAML file
     * @param title title of the dialog
     * @param start folder or file the dialog starts at; {@code null} for the default
     */
    record ChoosePathQuery(PathKind kind, String title, Path start) {

        /**
         * Validates the components.
         *
         * @param kind  not {@code null}
         * @param title text or {@code null} for an empty title
         * @param start path or {@code null}
         */
        public ChoosePathQuery {
            Objects.requireNonNull(kind, "kind");
            title = title == null ? "" : title;
        }
    }
}
