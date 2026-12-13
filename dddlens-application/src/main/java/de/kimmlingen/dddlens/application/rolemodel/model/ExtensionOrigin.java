package de.kimmlingen.dddlens.application.rolemodel.model;

/**
 * Where a loaded extension comes from.
 */
public enum ExtensionOrigin {

    /** Shipped with dddlens. */
    BUILT_IN,

    /** Named in the section {@code plugins} of the workspace file. */
    WORKSPACE,

    /** Named with {@code --plugin} on the command line. */
    COMMAND_LINE,

    /** A dependency of the Maven plugin in the POM of the project. */
    MAVEN_PLUGIN,

    /** Loaded by dddlens itself when the workspace needs it, e.g. for deliveries. */
    ON_DEMAND;

    /**
     * Returns the origin in lower case with hyphens, as it appears in reports and exports.
     *
     * @return e.g. {@code built-in}
     */
    public String label() {
        return name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
    }
}
