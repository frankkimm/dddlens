package de.kimmlingen.dddlens.domain.deployment;

import java.util.List;
import java.util.Objects;

/**
 * The text files of a fetched state of a repository that may hold definitions of deliveries.
 *
 * @param repository address of the repository as written in the workspace or a definition
 * @param ref        the state: branch, tag or commit
 * @param files      the files, each with its path inside the repository
 */
public record DefinitionFiles(String repository, String ref, List<File> files) {

    /**
     * Validates and copies.
     *
     * @param repository not {@code null}
     * @param ref        not {@code null}
     * @param files      {@code null} becomes empty
     */
    public DefinitionFiles {
        Objects.requireNonNull(repository, "repository");
        Objects.requireNonNull(ref, "ref");
        files = files == null ? List.of() : List.copyOf(files);
    }

    /**
     * A text file.
     *
     * @param path path inside the repository with {@code /}
     * @param text content
     */
    public record File(String path, String text) {

        /**
         * Validates.
         *
         * @param path not {@code null}
         * @param text not {@code null}
         */
        public File {
            Objects.requireNonNull(path, "path");
            Objects.requireNonNull(text, "text");
        }
    }
}
