package de.kimmlingen.dddlens.domain.workspace;

import java.nio.file.Path;
import java.util.Objects;

/**
 * A further source of process models of an application: a file or folder, a folder in a copy of a repository, or an
 * artifact whose entries hold models. Models from these sources are versions of processes of the application.
 *
 * @param kind       kind of the source
 * @param path       file or folder, resolved against the workspace file; with a repository the folder in its copy,
 *                   empty for its root; {@code null} for an artifact
 * @param repository repository dddlens fetches; only for {@link Kind#REPOSITORY}
 * @param artifact   coordinates {@code group:artifact[:version]}; only for {@link Kind#ARTIFACT}
 */
public record ProcessSource(Kind kind, Path path, RepositorySource repository, String artifact) {

    /** Kinds of sources. */
    public enum Kind {
        /** A file or folder. */
        FILE,
        /** A folder in a copy of a repository. */
        REPOSITORY,
        /** A Maven artifact with models among its entries. */
        ARTIFACT
    }

    /**
     * Checks that each kind has what it needs.
     *
     * @param kind       kind; not {@code null}
     * @param path       path; needed for a file
     * @param repository repository; needed for a repository
     * @param artifact   coordinates; needed for an artifact
     */
    public ProcessSource {
        Objects.requireNonNull(kind, "kind");
        artifact = artifact == null || artifact.isBlank() ? null : artifact.strip();
        switch (kind) {
            case FILE -> {
                if (path == null) {
                    throw new IllegalArgumentException("a source of process models needs a path");
                }
            }
            case REPOSITORY -> {
                if (repository == null) {
                    throw new IllegalArgumentException("a source of process models needs a repository");
                }
                path = path == null ? Path.of("") : path;
            }
            case ARTIFACT -> {
                if (artifact == null || artifact.split(":").length < 2) {
                    throw new IllegalArgumentException("a source of process models needs an artifact group:artifact");
                }
            }
            default -> throw new IllegalArgumentException("unknown kind " + kind);
        }
    }

    /**
     * Short text of the source, for the origin of a model.
     *
     * @return path, repository and folder, or artifact
     */
    public String label() {
        return switch (kind) {
            case FILE -> path.getFileName() == null ? path.toString() : path.getFileName().toString();
            case REPOSITORY -> repository.url().replaceAll("^.*/", "").replaceAll("\\.git$", "")
                + (path.toString().isEmpty() ? "" : "/" + path.toString().replace('\\', '/'));
            case ARTIFACT -> artifact;
        };
    }
}
