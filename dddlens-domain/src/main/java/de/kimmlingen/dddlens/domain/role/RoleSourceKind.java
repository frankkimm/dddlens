package de.kimmlingen.dddlens.domain.role;

/**
 * Kind of source of a role assignment, ordered by precedence (highest first).
 */
public enum RoleSourceKind {
    /** DomainLifeCycles marker interface in the code. */
    CODE_MARKER_DLC(true),
    /** jMolecules annotation or interface in the code. */
    JMOLECULES(true),
    /** Single assignment in the YAML configuration. */
    YAML_CLASS(false),
    /** Pattern rule in the YAML configuration. */
    YAML_RULE(false),
    /** Heuristic, only if switched on. */
    HEURISTIC(false),
    /** Convention of dddlens, e.g. a rule of the architecture profile; lowest precedence, only for types no other
     *  source decides. */
    CONVENTION(false);

    private final boolean code;

    RoleSourceKind(final boolean code) {
        this.code = code;
    }

    /**
     * Tells whether the role is expressed in the code of the analysed application.
     *
     * @return {@code true} for code markers and annotations
     */
    public boolean isCode() {
        return code;
    }

    /**
     * Rank for precedence; lower values win.
     *
     * @return the rank
     */
    public int rank() {
        return ordinal();
    }
}
