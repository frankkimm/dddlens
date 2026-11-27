package de.kimmlingen.dddlens.domain.usecase;

/**
 * Access of a port method to a table as set in the configuration, instead of the access derived from method names.
 */
public enum ConfiguredAccess {

    /** Reads only. */
    READ,

    /** Writes, and may read as well. */
    WRITE,

    /** Does not use the table in a way the views show; the table is left out for the method. */
    NONE;

    /**
     * Returns the access of an endpoint for this setting.
     *
     * @return the access; {@code null} for {@link #NONE}
     */
    public AccessKind access() {
        return switch (this) {
            case READ -> AccessKind.READ;
            case WRITE -> AccessKind.WRITE;
            case NONE -> null;
        };
    }
}
