package de.kimmlingen.dddlens.spi;

/**
 * Version of the extension points. An extension names the version it was built for in its {@link Extension}.
 */
public final class SpiVersion {

    /** Major version; 0 while the extension points are not yet stable. */
    public static final int MAJOR = 0;

    /** Minor version. */
    public static final int MINOR = 2;

    /** The version as text, e.g. {@code 0.2}. */
    public static final String CURRENT = MAJOR + "." + MINOR;

    private SpiVersion() {
    }

    /**
     * Tells whether an extension built for a version can be loaded: same major version and a minor version not newer
     * than the current one; before 1.0 the version must match exactly.
     *
     * @param version version the extension was built for, e.g. {@code 0.2}
     * @return {@code true} if it can be loaded
     */
    public static boolean supports(final String version) {
        if (version == null) {
            return false;
        }
        final String[] parts = version.strip().split("\\.");
        if (parts.length != 2) {
            return false;
        }
        try {
            final int major = Integer.parseInt(parts[0]);
            final int minor = Integer.parseInt(parts[1]);
            if (major != MAJOR) {
                return false;
            }
            return MAJOR == 0 ? minor == MINOR : minor <= MINOR;
        } catch (final NumberFormatException e) {
            return false;
        }
    }
}
