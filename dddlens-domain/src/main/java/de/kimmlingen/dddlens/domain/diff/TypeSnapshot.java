package de.kimmlingen.dddlens.domain.diff;

import de.kimmlingen.dddlens.domain.export.ExportedRole;
import de.kimmlingen.dddlens.domain.export.ExportedType;
import java.util.Collections;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * What the comparison looks at of a type in one state.
 *
 * @param roles   effective roles, DDD before hexagonal
 * @param details details of all roles, sorted by key
 * @param sources sources of the roles in the order of the roles, e.g. {@code YAML_RULE entities}
 * @param layer   layer; {@code null} if unknown
 * @param module  module; {@code null} if unknown
 */
public record TypeSnapshot(List<String> roles, SortedMap<String, String> details, List<String> sources,
        String layer, String module) {

    /**
     * Normalises the components.
     *
     * @param roles   roles; {@code null} becomes empty
     * @param details details; {@code null} becomes empty
     * @param sources sources; {@code null} becomes empty
     * @param layer   layer or {@code null}
     * @param module  module or {@code null}
     */
    public TypeSnapshot {
        roles = roles == null ? List.of() : List.copyOf(roles);
        details = Collections.unmodifiableSortedMap(details == null ? new TreeMap<>() : new TreeMap<>(details));
        sources = sources == null ? List.of() : List.copyOf(sources);
    }

    /**
     * Takes the snapshot of an exported type.
     *
     * @param type the type
     * @return the snapshot
     */
    public static TypeSnapshot of(final ExportedType type) {
        final SortedMap<String, String> details = new TreeMap<>();
        type.roles().forEach(role -> details.putAll(role.details()));
        return new TypeSnapshot(type.rolePair().roles(), details,
            type.roles().stream().map(ExportedRole::source).toList(), type.layer(), type.module());
    }

    /**
     * Describes the roles with their details, e.g. {@code AGGREGATE_ROOT (identityField: orderId)}.
     *
     * @return the description; {@code –} without role
     */
    public String describe() {
        if (roles.isEmpty()) {
            return "–";
        }
        final String text = String.join(", ", roles);
        if (details.isEmpty()) {
            return text;
        }
        return text + " (" + String.join(", ", details.entrySet().stream()
            .map(entry -> entry.getKey() + ": " + entry.getValue()).toList()) + ")";
    }

    /**
     * Describes the placement, e.g. {@code Domain, shop-domain}.
     *
     * @return layer and module; {@code –} if neither is known
     */
    public String describePlacement() {
        if (layer == null && module == null) {
            return "–";
        }
        if (layer == null) {
            return module;
        }
        return module == null ? layer : layer + ", " + module;
    }
}
