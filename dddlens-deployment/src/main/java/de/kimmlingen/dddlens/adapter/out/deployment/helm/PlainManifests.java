package de.kimmlingen.dddlens.adapter.out.deployment.helm;

import de.kimmlingen.dddlens.spi.deployment.RenderResult;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Plain manifests in a folder without {@code Chart.yaml}, or in a single YAML file: the YAML files of the folder and
 * its subfolders in the order of their paths, each document marked with its file as {@code helm template} marks the
 * templates, so that a resource leads to its line. The templates of a single file lie in its folder.
 */
final class PlainManifests {

    private PlainManifests() {
    }

    /**
     * Whether a path holds plain manifests instead of a chart.
     *
     * @param path the folder or file named as chart
     * @return {@code true} for a folder without {@code Chart.yaml} and for a YAML file
     */
    static boolean applies(final Path path) {
        return path != null && (Files.isDirectory(path) && !Files.isRegularFile(path.resolve("Chart.yaml"))
            || Files.isRegularFile(path) && yaml(path));
    }

    /**
     * Reads the manifests of a folder or a file.
     *
     * @param path the folder or file
     * @return the documents of all YAML files; a failure if a file cannot be read
     */
    static RenderResult read(final Path path) {
        final boolean single = Files.isRegularFile(path);
        final Path folder = single ? path.toAbsolutePath().getParent() : path;
        final StringBuilder manifests = new StringBuilder();
        final String name = folder.getFileName() == null ? "manifests" : folder.getFileName().toString();
        try {
            final List<Path> found;
            if (single) {
                found = List.of(path.toAbsolutePath());
            } else {
                try (Stream<Path> files = Files.walk(folder)) {
                    found = files.filter(Files::isRegularFile).filter(PlainManifests::yaml).sorted().toList();
                }
            }
            for (final Path file : found) {
                final String relative = folder.relativize(file).toString().replace('\\', '/');
                for (final String document : Files.readString(file, StandardCharsets.UTF_8).split("(?m)^---\\s*$")) {
                    if (!document.isBlank()) {
                        manifests.append("---\n# Source: ").append(name).append('/').append(relative).append('\n')
                            .append(document.strip()).append('\n');
                    }
                }
            }
        } catch (final IOException | UncheckedIOException e) {
            return RenderResult.failed(RenderResult.Failure.FAILED, "the manifests in " + path
                + " cannot be read: " + e.getMessage());
        }
        return RenderResult.rendered(manifests.toString());
    }

    private static boolean yaml(final Path file) {
        final String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".yaml") || name.endsWith(".yml");
    }
}
