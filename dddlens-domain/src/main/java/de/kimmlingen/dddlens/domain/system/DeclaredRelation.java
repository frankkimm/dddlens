package de.kimmlingen.dddlens.domain.system;

/**
 * Relationship declared in the workspace file. It connects an application (through one of its clients) or an
 * external system with an application (optionally through one of its interfaces) or an external system, and may
 * fix the kind of the relationship.
 *
 * @param from          name of the using application or external system
 * @param to            name of the offering application or external system
 * @param client        client of the using application, simple or qualified name; {@code null} if {@code from} is
 *                      an external system
 * @param interfaceName offered interface of the target application, simple or qualified name, or {@code null}
 * @param kind          declared kind, or {@code null}
 * @param prefix        path prefix under which the client reaches the target, or {@code null}
 * @param location      position in the workspace file, or {@code null}
 */
public record DeclaredRelation(String from, String to, String client, String interfaceName, RelationKind kind,
        String prefix, SourceLocation location) {

    /**
     * Validates the components; blank texts become {@code null}.
     *
     * @param from          using participant, not blank
     * @param to            offering participant, not blank
     * @param client        client or {@code null}
     * @param interfaceName interface or {@code null}
     * @param kind          kind or {@code null}
     * @param prefix        prefix or {@code null}
     * @param location      position or {@code null}
     */
    public DeclaredRelation {
        if (from == null || from.isBlank() || to == null || to.isBlank()) {
            throw new IllegalArgumentException("a relation needs from and to");
        }
        from = from.strip();
        to = to.strip();
        client = blankToNull(client);
        interfaceName = blankToNull(interfaceName);
        prefix = blankToNull(prefix);
    }

    /**
     * Position for messages.
     *
     * @return {@code " at line …, column …"} or empty
     */
    public String at() {
        return location == null ? "" : " at " + location;
    }

    private static String blankToNull(final String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
