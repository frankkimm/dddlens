package de.kimmlingen.dddlens.domain.export;

import java.util.Collections;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Effective role of a type in a model export. Family, role and kind of source are text, so that values unknown to
 * this version of dddlens stay readable.
 *
 * @param family     role family, {@code DDD} or {@code HEXAGONAL}
 * @param role       name of the role
 * @param sourceKind kind of source of the assignment
 * @param sourceRef  reference within the source; {@code null} if none
 * @param priority   priority of the source
 * @param details    set details of the role, sorted by key; lists are joined with a comma
 * @param overruled  overruled roles of the same family, in order of precedence
 */
public record ExportedRole(String family, String role, String sourceKind, String sourceRef, int priority,
        SortedMap<String, String> details, List<String> overruled) {

    /**
     * Validates and normalises the components.
     *
     * @param family     not blank
     * @param role       not blank
     * @param sourceKind kind; {@code null} becomes empty
     * @param sourceRef  reference or {@code null}; blank becomes {@code null}
     * @param priority   priority
     * @param details    details; {@code null} becomes empty
     * @param overruled  roles; {@code null} becomes empty
     */
    public ExportedRole {
        if (family == null || family.isBlank() || role == null || role.isBlank()) {
            throw new IllegalArgumentException("family and role must not be blank");
        }
        sourceKind = sourceKind == null ? "" : sourceKind;
        sourceRef = sourceRef == null || sourceRef.isBlank() ? null : sourceRef;
        details = Collections.unmodifiableSortedMap(details == null ? new TreeMap<>() : new TreeMap<>(details));
        overruled = overruled == null ? List.of() : List.copyOf(overruled);
    }

    /**
     * Describes the source of the assignment, e.g. {@code YAML_RULE entities}.
     *
     * @return kind and reference
     */
    public String source() {
        return sourceRef == null ? sourceKind : sourceKind + " " + sourceRef;
    }
}
