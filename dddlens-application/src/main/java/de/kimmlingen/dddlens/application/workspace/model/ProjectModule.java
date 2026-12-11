package de.kimmlingen.dddlens.application.workspace.model;

import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * A module of a Maven project, read from its effective model without building it, or a project of a Gradle build,
 * read from its scripts.
 *
 * @param coordinate      group, artifact and version of the module
 * @param directory       folder of the module
 * @param sourceRoots     existing source folders
 * @param resourceRoots   existing resource folders; copied unfiltered next to the compiled classes
 * @param outputDirectory class folder of a build ({@code target/classes}, with Gradle
 *                        {@code build/classes/java/main}); need not exist
 * @param release         language level, or {@code null} if the project names none
 * @param encoding        encoding of the sources
 * @param packaging       packaging, e.g. {@code jar} or {@code pom}
 */
public record ProjectModule(ArtifactCoordinate coordinate, Path directory, List<Path> sourceRoots,
        List<Path> resourceRoots, Path outputDirectory, String release, String encoding, String packaging) {

    /**
     * Checks and copies the components.
     *
     * @param coordinate      coordinate with version; required
     * @param directory       folder; required
     * @param sourceRoots     folders or {@code null}
     * @param resourceRoots   folders or {@code null}
     * @param outputDirectory class folder; required
     * @param release         level or {@code null}; blank counts as missing
     * @param encoding        encoding or {@code null} for UTF-8
     * @param packaging       packaging or {@code null} for {@code jar}
     */
    public ProjectModule {
        Objects.requireNonNull(coordinate, "coordinate");
        Objects.requireNonNull(directory, "directory");
        Objects.requireNonNull(outputDirectory, "outputDirectory");
        sourceRoots = sourceRoots == null ? List.of() : List.copyOf(sourceRoots);
        resourceRoots = resourceRoots == null ? List.of() : List.copyOf(resourceRoots);
        release = release == null || release.isBlank() ? null : release.strip();
        encoding = encoding == null || encoding.isBlank() ? "UTF-8" : encoding.strip();
        packaging = packaging == null || packaging.isBlank() ? "jar" : packaging.strip();
    }

    /**
     * Whether the module has classes of its own to analyse: no aggregator and at least one source folder.
     *
     * @return {@code true} if analysable
     */
    public boolean analysable() {
        return !"pom".equals(packaging) && !sourceRoots.isEmpty();
    }

    /**
     * Whether a build left compiled classes in the output directory.
     *
     * @return {@code true} if the output directory contains at least one class file
     */
    public boolean hasClasses() {
        if (!Files.isDirectory(outputDirectory)) {
            return false;
        }
        try (Stream<Path> files = Files.walk(outputDirectory)) {
            return files.anyMatch(file -> file.toString().endsWith(".class"));
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
