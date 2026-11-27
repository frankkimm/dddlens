package de.kimmlingen.dddlens.domain.export;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Type of a model export with its effective roles and its placement.
 *
 * @param name              qualified name
 * @param kind              kind of type, e.g. {@code CLASS}
 * @param roles             effective roles, DDD before hexagonal; empty for a type without role
 * @param layer             name of the layer; {@code null} if unknown
 * @param layerAbbreviation abbreviation of the layer; {@code null} if unknown
 * @param module            name of the module; {@code null} if unknown
 * @param fields            fields by name with the qualified name of their type, in the order of declaration
 */
public record ExportedType(String name, String kind, List<ExportedRole> roles, String layer,
        String layerAbbreviation, String module, Map<String, String> fields) {

    /** Family of the DDD roles. */
    public static final String DDD = "DDD";

    /** Family of the hexagonal roles. */
    public static final String HEXAGONAL = "HEXAGONAL";

    /**
     * Validates and normalises the components.
     *
     * @param name              not blank
     * @param kind              kind; {@code null} becomes empty
     * @param roles             roles; {@code null} becomes empty
     * @param layer             layer or {@code null}
     * @param layerAbbreviation abbreviation or {@code null}
     * @param module            module or {@code null}
     * @param fields            fields; {@code null} becomes empty
     */
    public ExportedType {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("type name must not be blank");
        }
        kind = kind == null ? "" : kind;
        roles = roles == null ? List.of() : List.copyOf(roles);
        fields = fields == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }

    /**
     * Creates a type without fields, as older exports have it.
     *
     * @param name              not blank
     * @param kind              kind
     * @param roles             roles
     * @param layer             layer or {@code null}
     * @param layerAbbreviation abbreviation or {@code null}
     * @param module            module or {@code null}
     */
    public ExportedType(final String name, final String kind, final List<ExportedRole> roles, final String layer,
            final String layerAbbreviation, final String module) {
        this(name, kind, roles, layer, layerAbbreviation, module, null);
    }

    /**
     * Returns the roles of both families, the parts of the pair that decide whether the role of a type changed.
     *
     * @return DDD role and hexagonal role, each empty if the type has none
     */
    public RolePair rolePair() {
        return new RolePair(role(DDD), role(HEXAGONAL));
    }

    /**
     * Returns the simple name without package.
     *
     * @return the simple name
     */
    public String simpleName() {
        return name.substring(name.lastIndexOf('.') + 1);
    }

    /**
     * Tells whether layer or module are known.
     *
     * @return {@code true} if the type has a placement
     */
    public boolean hasPlacement() {
        return layer != null || module != null;
    }

    /**
     * Tells whether the type has a role of the given name.
     *
     * @param role name of the role, e.g. {@code PRIMARY_PORT}
     * @return {@code true} if one of the roles has that name
     */
    public boolean hasRole(final String role) {
        return roles.stream().anyMatch(candidate -> candidate.role().equals(role));
    }

    private String role(final String family) {
        return roles.stream().filter(role -> family.equals(role.family())).map(ExportedRole::role).findFirst()
            .orElse("");
    }

    /**
     * DDD role and hexagonal role of a type.
     *
     * @param ddd       DDD role, empty without one
     * @param hexagonal hexagonal role, empty without one
     */
    public record RolePair(String ddd, String hexagonal) {

        /**
         * Validates the components.
         *
         * @param ddd       not {@code null}
         * @param hexagonal not {@code null}
         */
        public RolePair {
            Objects.requireNonNull(ddd, "ddd");
            Objects.requireNonNull(hexagonal, "hexagonal");
        }

        /**
         * Tells whether the type has no role.
         *
         * @return {@code true} without any role
         */
        public boolean isEmpty() {
            return ddd.isEmpty() && hexagonal.isEmpty();
        }

        /**
         * Returns the roles as list, DDD before hexagonal.
         *
         * @return the roles that are set
         */
        public List<String> roles() {
            return Stream.of(ddd, hexagonal).filter(role -> !role.isEmpty()).toList();
        }
    }
}
