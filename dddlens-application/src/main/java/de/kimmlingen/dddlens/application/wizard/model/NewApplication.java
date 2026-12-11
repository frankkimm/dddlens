package de.kimmlingen.dddlens.application.wizard.model;

import java.util.List;
import java.util.Objects;

/**
 * An application the wizard adds to a workspace file, with paths as they are written: relative to the folder of the
 * workspace file where possible.
 *
 * @param name          name
 * @param version       version of the project; {@code null} if unknown
 * @param directory     project folder, or for a repository a folder inside the copy; {@code null} if none
 * @param repositoryUrl Git URL of a fetched project; {@code null} for a local one
 * @param commit        full commit to fetch; {@code null} unless a repository is fetched at a commit
 * @param tag           tag to fetch; {@code null} unless a repository is fetched at a tag
 * @param source        {@code classes} or {@code sources}
 * @param config        the configuration file
 * @param output        the output folder
 * @param analysis      modules analysed, {@code groupId:artifactId}
 * @param classpath     modules only for the class path
 * @param buildDirectory folder the build command runs in; {@code null} without build
 * @param buildCommand  build command; {@code null} without build
 */
public record NewApplication(String name, String version, String directory, String repositoryUrl, String commit,
        String tag, String source, String config, String output, List<String> analysis, List<String> classpath,
        String buildDirectory, String buildCommand) {

    /**
     * Validates and copies the components.
     *
     * @param name           not {@code null}
     * @param version        any
     * @param directory      any
     * @param repositoryUrl  any
     * @param commit         any
     * @param tag            any
     * @param source         not {@code null}
     * @param config         not {@code null}
     * @param output         not {@code null}
     * @param analysis       {@code null} becomes empty
     * @param classpath      {@code null} becomes empty
     * @param buildDirectory any
     * @param buildCommand   any
     */
    public NewApplication {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(config, "config");
        Objects.requireNonNull(output, "output");
        analysis = analysis == null ? List.of() : List.copyOf(analysis);
        classpath = classpath == null ? List.of() : List.copyOf(classpath);
    }
}
