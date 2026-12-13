package de.kimmlingen.dddlens.application.recording.model;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Adds a further source of process models to an application in the workspace: a folder or file, a Git repository
 * with a folder in it, or an artifact. Exactly one of {@code path}, {@code repository} and {@code artifact} is given.
 *
 * @param application the application
 * @param path        a folder or file relative to the workspace file; {@code null} for another form
 * @param repository  URL of a Git repository; {@code null} for another form
 * @param commit      full commit hash or tag in the repository; {@code null} for the default branch
 * @param directory   folder in the repository; {@code null} for its root
 * @param artifact    Maven coordinate {@code group:artifact:version}; {@code null} for another form
 */
public record ProcessSourceCommand(String application, String path, String repository, String commit,
        String directory, String artifact) {

    /**
     * Checks that exactly one form is given and trims the values.
     *
     * @param application not {@code null}
     * @param path        blank becomes {@code null}
     * @param repository  blank becomes {@code null}
     * @param commit      blank becomes {@code null}; only with a repository
     * @param directory   blank becomes {@code null}; only with a repository
     * @param artifact    blank becomes {@code null}
     */
    public ProcessSourceCommand {
        Objects.requireNonNull(application, "application");
        path = text(path);
        repository = text(repository);
        commit = text(commit);
        directory = text(directory);
        artifact = text(artifact);
        final int forms = (path == null ? 0 : 1) + (repository == null ? 0 : 1) + (artifact == null ? 0 : 1);
        if (forms != 1) {
            throw new IllegalArgumentException("exactly one of path, repository and artifact must be given");
        }
        if (repository == null && (commit != null || directory != null)) {
            throw new IllegalArgumentException("commit and directory belong to a repository");
        }
    }

    /**
     * The source as the workspace file writes it.
     *
     * @return a path, or a map with {@code repository} ({@code url} and {@code commit} for a full hash, else
     *         {@code tag}) and {@code directory}, or a map with {@code artifact}
     */
    public Object entry() {
        if (path != null) {
            return path;
        }
        if (artifact != null) {
            return Map.of("artifact", artifact);
        }
        final Map<String, Object> source = new LinkedHashMap<>();
        final Map<String, String> location = new LinkedHashMap<>();
        location.put("url", repository);
        if (commit != null) {
            location.put(commit.matches("[0-9a-fA-F]{40}") ? "commit" : "tag", commit);
        }
        source.put("repository", location);
        if (directory != null) {
            source.put("directory", directory);
        }
        return source;
    }

    private static String text(final String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
