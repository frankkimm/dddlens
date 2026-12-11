package de.kimmlingen.dddlens.application.diagrams.model;

import java.util.List;
import java.util.Objects;

/**
 * Maven coordinates of a renderer artifact and of the library versions that replace those of the renderer.
 *
 * @param name            name of the renderer; artifact {@code de.kimmlingen.dddlens:dddlens-renderer-<name>}
 * @param version         version of the renderer artifact, the version of dddlens
 * @param managedVersions libraries in other versions, as {@code groupId:artifactId:version}
 */
public record RendererCoordinates(String name, String version, List<String> managedVersions) {

    /** Group of the renderer artifacts. */
    public static final String GROUP = "de.kimmlingen.dddlens";

    /**
     * Validates the components.
     *
     * @param name            name; must not be {@code null}
     * @param version         version; must not be {@code null}
     * @param managedVersions libraries; {@code null} becomes empty
     */
    public RendererCoordinates {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(version, "version");
        managedVersions = managedVersions == null ? List.of() : List.copyOf(managedVersions);
    }

    /**
     * Returns the artifact id of the renderer.
     *
     * @return {@code dddlens-renderer-<name>}
     */
    public String artifactId() {
        return "dddlens-renderer-" + name;
    }

    @Override
    public String toString() {
        return GROUP + ":" + artifactId() + ":" + version;
    }
}
