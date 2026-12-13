package de.kimmlingen.dddlens.application.exploration.model;

import java.nio.file.Path;
import java.util.List;

/**
 * The start scripts written into the folder {@code bin/} of the central folder, with how to add that folder to the
 * {@code PATH}; dddlens does not change the {@code PATH} itself.
 *
 * @param folder   the folder {@code bin/}
 * @param written  the scripts written, empty if the running process knows no program of its own
 * @param pathHint how to add the folder to the {@code PATH} on this system, as a command to copy
 * @param onPath   whether the folder is on the {@code PATH} already
 */
public record StartScripts(Path folder, List<Path> written, String pathHint, boolean onPath) {

    /**
     * Copies the list.
     *
     * @param folder   the folder
     * @param written  {@code null} becomes empty
     * @param pathHint the hint
     * @param onPath   whether the folder is on the path
     */
    public StartScripts {
        written = written == null ? List.of() : List.copyOf(written);
    }
}
