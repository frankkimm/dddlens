package de.kimmlingen.dddlens.application.recording.model;

import java.util.List;

/**
 * The sources of process models the workspace file names for an application after a change.
 *
 * @param application the application
 * @param sources     its further sources, as text
 */
public record ProcessSourceResult(String application, List<String> sources) {

    /**
     * Copies the list.
     *
     * @param application the application
     * @param sources     {@code null} becomes empty
     */
    public ProcessSourceResult {
        sources = sources == null ? List.of() : List.copyOf(sources);
    }
}
