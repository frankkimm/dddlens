package de.kimmlingen.dddlens.bootstrap;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Input of a dddlens run, independent of Maven.
 *
 * @param configFile         configuration file ({@code dddlens.yaml})
 * @param analysisEntries    class directories and archives to analyse
 * @param classpath          dependencies needed to resolve types
 * @param outputDirectory    output directory
 * @param strict             {@code true} to raise strict-capable warnings to errors
 * @param applicationName    name of the application, for the footer of the diagrams; {@code null} if unknown
 * @param applicationVersion version of the application; {@code null} if unknown
 */
public record DddlensRequest(Path configFile, List<Path> analysisEntries, List<Path> classpath,
        Path outputDirectory, boolean strict, String applicationName, String applicationVersion) {

    /**
     * Validates the components and copies the lists.
     *
     * @param configFile         configuration file
     * @param analysisEntries    analysed entries
     * @param classpath          dependencies; {@code null} becomes empty
     * @param outputDirectory    output directory
     * @param strict             strict mode
     * @param applicationName    name of the application
     * @param applicationVersion version of the application
     */
    public DddlensRequest {
        Objects.requireNonNull(configFile, "configFile");
        Objects.requireNonNull(outputDirectory, "outputDirectory");
        analysisEntries = List.copyOf(Objects.requireNonNull(analysisEntries, "analysisEntries"));
        classpath = classpath == null ? List.of() : List.copyOf(classpath);
    }

    /**
     * Creates a request without name and version of the application.
     *
     * @param configFile      configuration file
     * @param analysisEntries analysed entries
     * @param classpath       dependencies
     * @param outputDirectory output directory
     * @param strict          strict mode
     */
    public DddlensRequest(final Path configFile, final List<Path> analysisEntries, final List<Path> classpath,
            final Path outputDirectory, final boolean strict) {
        this(configFile, analysisEntries, classpath, outputDirectory, strict, null, null);
    }
}
