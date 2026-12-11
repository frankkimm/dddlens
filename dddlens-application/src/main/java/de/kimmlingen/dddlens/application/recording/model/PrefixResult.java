package de.kimmlingen.dddlens.application.recording.model;

import de.kimmlingen.dddlens.domain.api.PrefixMapping;
import java.util.List;

/**
 * The prefixes of a frontend after a change, as the workspace file now names them.
 *
 * @param frontend the frontend
 * @param prefixes its prefixes
 */
public record PrefixResult(String frontend, List<PrefixMapping> prefixes) {

    /**
     * Copies the list.
     *
     * @param frontend the frontend
     * @param prefixes {@code null} becomes empty
     */
    public PrefixResult {
        prefixes = prefixes == null ? List.of() : List.copyOf(prefixes);
    }
}
