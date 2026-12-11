package de.kimmlingen.dddlens.application.comparison.model;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Where a model export to compare comes from.
 */
public sealed interface ModelSource {

    /**
     * Returns the name of the state for messages and reports.
     *
     * @return the label
     */
    String label();

    /**
     * Export file.
     *
     * @param file  the file
     * @param label name of the state
     */
    record FileSource(Path file, String label) implements ModelSource {

        /**
         * Validates the components.
         *
         * @param file  not {@code null}
         * @param label label; blank or {@code null} becomes the file with {@code /} as separator
         */
        public FileSource {
            Objects.requireNonNull(file, "file");
            label = label == null || label.isBlank() ? file.toString().replace('\\', '/') : label;
        }

        /**
         * Creates the source with the file as label.
         *
         * @param file the file
         */
        public FileSource(final Path file) {
            this(file, null);
        }
    }

    /**
     * Output directory of a run that contains {@code model.json} or, in the German naming scheme, {@code modell.json}.
     *
     * @param directory the directory
     * @param label     name of the state
     */
    record DirectorySource(Path directory, String label) implements ModelSource {

        /**
         * Validates the components.
         *
         * @param directory not {@code null}
         * @param label     label; blank or {@code null} becomes the directory with {@code /} as separator
         */
        public DirectorySource {
            Objects.requireNonNull(directory, "directory");
            label = label == null || label.isBlank() ? directory.toString().replace('\\', '/') : label;
        }

        /**
         * Creates the source with the directory as label.
         *
         * @param directory the directory
         */
        public DirectorySource(final Path directory) {
            this(directory, null);
        }
    }

    /**
     * Content already read, e.g. from a commit.
     *
     * @param label name of the state
     * @param json  content of the export
     */
    record TextSource(String label, String json) implements ModelSource {

        /**
         * Validates the components.
         *
         * @param label not blank
         * @param json  not {@code null}
         */
        public TextSource {
            if (label == null || label.isBlank()) {
                throw new IllegalArgumentException("label must not be blank");
            }
            Objects.requireNonNull(json, "json");
        }
    }
}
