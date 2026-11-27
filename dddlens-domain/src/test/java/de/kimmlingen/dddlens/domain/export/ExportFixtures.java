package de.kimmlingen.dddlens.domain.export;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Small model exports for the tests of the comparison.
 */
public final class ExportFixtures {

    /** Base package of the examples. */
    public static final String BASE = "com.example.shop";

    private ExportFixtures() {
    }

    /**
     * Creates an export with the current generator, so that edges and placement count as known.
     *
     * @param label label
     * @param types types
     * @return the export
     */
    public static ExportedModel model(final String label, final ExportedType... types) {
        return new ExportedModel(label, 1, "0.1.0", "en", application(), Arrays.asList(types), List.of(),
            List.of(), null);
    }

    /**
     * Creates an export.
     *
     * @param label     label
     * @param generator generator version or {@code null}
     * @param types     types
     * @param relations relations
     * @param findings  findings
     * @param edges     edges or {@code null}
     * @return the export
     */
    public static ExportedModel model(final String label, final String generator, final List<ExportedType> types,
            final List<ExportedRelation> relations, final List<ExportedFinding> findings, final ExportedEdges edges) {
        return new ExportedModel(label, 1, generator, "en", application(), types, relations, findings, edges);
    }

    /**
     * Returns the application of the examples.
     *
     * @return the application
     */
    public static ExportedApplication application() {
        return new ExportedApplication(BASE, "1.0.0", List.of("domain.."), List.of(), null, false);
    }

    /**
     * Creates a type with roles from a rule, in the domain layer of module {@code shop}.
     *
     * @param name  name relative to the base package
     * @param roles roles, each {@code FAMILY:ROLE}
     * @return the type
     */
    public static ExportedType type(final String name, final String... roles) {
        return new ExportedType(BASE + "." + name, "CLASS",
            Arrays.stream(roles).map(role -> role(role, "YAML_RULE", "rule", Map.of())).toList(), "Domain", "d",
            "shop");
    }

    /**
     * Creates a role.
     *
     * @param familyAndRole {@code FAMILY:ROLE}
     * @param kind          kind of source
     * @param ref           reference of the source
     * @param details       details
     * @return the role
     */
    public static ExportedRole role(final String familyAndRole, final String kind, final String ref,
            final Map<String, String> details) {
        final String[] parts = familyAndRole.split(":");
        return new ExportedRole(parts[0], parts[1], kind, ref, 0, new TreeMap<>(details), List.of());
    }

    /**
     * Creates a finding.
     *
     * @param category category
     * @param code     code
     * @param severity severity
     * @param type     name relative to the base package
     * @param message  message
     * @return the finding
     */
    public static ExportedFinding finding(final String category, final String code, final String severity,
            final String type, final String message) {
        return new ExportedFinding(category, code, severity, BASE + "." + type, message);
    }

    /**
     * Creates a relation.
     *
     * @param from  name relative to the base package
     * @param to    name relative to the base package
     * @param label label
     * @return the relation
     */
    public static ExportedRelation relation(final String from, final String to, final String label) {
        return new ExportedRelation(BASE + "." + from, BASE + "." + to, "CONTAINS", label, "ONE");
    }
}
