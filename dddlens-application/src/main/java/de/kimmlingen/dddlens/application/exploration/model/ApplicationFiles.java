package de.kimmlingen.dddlens.application.exploration.model;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * The files of an application to look at: its configuration, the workspace file and the JSON outputs of its last run,
 * e.g. the model export.
 *
 * @param application name of the application
 * @param files       the files, configuration first
 */
public record ApplicationFiles(String application, List<File> files) {

    /**
     * Validates the components and copies the list.
     *
     * @param application not {@code null}
     * @param files       not {@code null}
     */
    public ApplicationFiles {
        Objects.requireNonNull(application, "application");
        files = List.copyOf(files);
    }

    /** What a file is to the application. */
    public enum Kind {
        /** The configuration, {@code dddlens.yaml}. */
        CONFIGURATION,
        /** The workspace file the application is part of. */
        WORKSPACE,
        /** A JSON output of the last run, e.g. the model export. */
        OUTPUT
    }

    /**
     * One file.
     *
     * @param name     name to ask for its content by: the kind for configuration and workspace, else the file name
     * @param kind     what the file is
     * @param path     absolute path
     * @param bytes    size; {@code -1} if the file is missing
     * @param modified time of the last change; {@code null} if unknown or missing
     */
    public record File(String name, Kind kind, Path path, long bytes, Instant modified) {

        /**
         * Validates the components.
         *
         * @param name     not {@code null}
         * @param kind     not {@code null}
         * @param path     not {@code null}
         * @param bytes    size or {@code -1}
         * @param modified time or {@code null}
         */
        public File {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(path, "path");
        }
    }

    /**
     * The content of one file.
     *
     * @param file    the file
     * @param content its text in UTF-8
     */
    public record Content(File file, String content) {

        /**
         * Validates the components.
         *
         * @param file    not {@code null}
         * @param content not {@code null}
         */
        public Content {
            Objects.requireNonNull(file, "file");
            Objects.requireNonNull(content, "content");
        }
    }
}
