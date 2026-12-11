package de.kimmlingen.dddlens.application.rolemodel.model;

import java.util.Locale;
import java.util.Objects;

/**
 * How Lombok took part in compiling the sources.
 *
 * @param mode    way Lombok was used
 * @param version Lombok version of the project, or {@code null} if Lombok is not on its class path
 */
public record LombokUse(Mode mode, String version) {

    /** Lombok is not on the class path of the project. */
    public static final LombokUse NONE = new LombokUse(Mode.NONE, null);

    /**
     * Way Lombok was used.
     */
    public enum Mode {

        /** Not on the class path. */
        NONE,

        /** Through its agent in a compiler process. */
        AGENT,

        /** Through delombok before compiling. */
        DELOMBOK,

        /** On the class path, but neither way worked; generated members are missing. */
        UNAVAILABLE;

        /**
         * Name in exports, e.g. {@code agent}.
         *
         * @return lower-case name
         */
        public String fileName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * Checks that a version is given whenever Lombok is on the class path.
     *
     * @param mode    mode; required
     * @param version version; required unless the mode is {@link Mode#NONE}
     */
    public LombokUse {
        Objects.requireNonNull(mode, "mode");
        version = version == null || version.isBlank() ? null : version.strip();
        if (mode != Mode.NONE && version == null) {
            throw new IllegalArgumentException("Lombok in mode " + mode + " needs its version");
        }
        if (mode == Mode.NONE) {
            version = null;
        }
    }
}
