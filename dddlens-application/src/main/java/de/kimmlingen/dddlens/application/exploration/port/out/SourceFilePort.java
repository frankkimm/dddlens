package de.kimmlingen.dddlens.application.exploration.port.out;

import java.nio.file.Path;
import java.util.Optional;

/**
 * Finds the source file of a type in the project folder of an application, for showing it read-only.
 */
public interface SourceFilePort {

    /**
     * Finds the source file of a type.
     *
     * @param projectDirectory folder of the project
     * @param type             qualified name; for a nested type the file of its outermost type
     * @return the file, empty if the project has no source of the type
     */
    Optional<Path> locate(Path projectDirectory, String type);
}
