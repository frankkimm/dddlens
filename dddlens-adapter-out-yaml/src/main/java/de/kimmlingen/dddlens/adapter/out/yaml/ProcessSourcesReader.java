package de.kimmlingen.dddlens.adapter.out.yaml;

import com.fasterxml.jackson.databind.JsonNode;
import de.kimmlingen.dddlens.domain.workspace.ProcessSource;
import de.kimmlingen.dddlens.domain.workspace.RepositorySource;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the further sources of process models of an application entry of the workspace file
 * ({@code applications[].processes}): each a path relative to the workspace file, a map with {@code repository} and
 * an optional {@code directory} in its copy, or a map with {@code artifact}.
 */
final class ProcessSourcesReader {

    private ProcessSourcesReader() {
    }

    /**
     * Reads the entries.
     *
     * @param directory folder of the workspace file
     * @param entries   the entries; {@code null} for none
     * @return the sources
     * @throws IllegalArgumentException for an entry of another form
     */
    static List<ProcessSource> read(final Path directory, final List<JsonNode> entries) {
        final List<ProcessSource> sources = new ArrayList<>();
        for (final JsonNode entry : entries == null ? List.<JsonNode>of() : entries) {
            if (entry.isTextual()) {
                sources.add(new ProcessSource(ProcessSource.Kind.FILE, path(directory, entry.asText()), null, null));
            } else if (entry.isObject() && entry.size() == 1 && entry.path("artifact").isTextual()) {
                sources.add(new ProcessSource(ProcessSource.Kind.ARTIFACT, null, null,
                    entry.path("artifact").asText()));
            } else if (entry.isObject() && entry.path("repository").isObject() && (entry.size() == 1
                || entry.size() == 2 && entry.path("directory").isTextual())) {
                final JsonNode repository = entry.path("repository");
                sources.add(new ProcessSource(ProcessSource.Kind.REPOSITORY,
                    path(Path.of(""), entry.path("directory").asText("")), new RepositorySource(
                        RepositorySource.resolved(repository.path("url").asText(null), directory),
                        repository.path("commit").asText(null),
                        repository.path("tag").asText(null)), null));
            } else {
                throw new IllegalArgumentException("an entry of processes is a path, a map with repository and "
                    + "directory, or a map with artifact: " + entry);
            }
        }
        return sources;
    }

    private static Path path(final Path directory, final String text) {
        try {
            return directory.resolve(text.strip()).normalize();
        } catch (final InvalidPathException e) {
            throw new IllegalArgumentException("invalid path '" + text + "' in processes", e);
        }
    }
}
