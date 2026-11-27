package de.kimmlingen.dddlens.domain.analysis;

import java.util.Locale;

/**
 * Result of the choice of the architecture profile.
 */
public enum AnalysisStatus {

    /** A profile was chosen clearly or given by the user; all its candidates are taken over. */
    COMPLETE,

    /** No profile reached the minimum score or two came too close; only candidates with high confidence count. */
    PARTIAL;

    /**
     * Name in the outputs.
     *
     * @return the lower-case name, e.g. {@code complete}
     */
    public String label() {
        return name().toLowerCase(Locale.ROOT);
    }
}
