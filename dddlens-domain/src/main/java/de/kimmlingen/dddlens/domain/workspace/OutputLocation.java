package de.kimmlingen.dddlens.domain.workspace;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Output directory of an application in a workspace.
 *
 * @param directory absolute, normalised output directory
 * @param explicit  {@code true} if the workspace file names it, {@code false} for the default
 */
public record OutputLocation(Path directory, boolean explicit) {

    /**
     * Normalises the directory.
     *
     * @param directory output directory; must be absolute
     * @param explicit  whether it is named in the workspace file
     */
    public OutputLocation {
        Objects.requireNonNull(directory, "directory");
        if (!directory.isAbsolute()) {
            throw new IllegalArgumentException("output directory must be absolute: " + directory);
        }
        directory = directory.normalize();
    }
}
