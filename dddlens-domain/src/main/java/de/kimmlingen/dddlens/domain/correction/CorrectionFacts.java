package de.kimmlingen.dddlens.domain.correction;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * What the policy needs to know about a type and its application to judge a correction.
 *
 * @param type        the type
 * @param known       {@code true} if the type is part of the model
 * @param codeRoles   roles the type has from the code (markers or annotations)
 * @param singleEntry {@code true} if the configuration has a single assignment for it
 * @param fields      fields of the type by name with their type
 * @param identities  types with the role identity
 * @param aggregates  aggregate roots of the application
 * @param parts       names of the parts of the application
 */
public record CorrectionFacts(TypeRef type, boolean known, List<Role> codeRoles, boolean singleEntry,
        SortedMap<String, TypeRef> fields, SortedSet<TypeRef> identities, SortedSet<TypeRef> aggregates,
        Set<String> parts, List<Role> conventionRoles) {

    /**
     * Copies the collections.
     *
     * @param type        not {@code null}
     * @param known       any
     * @param codeRoles   {@code null} becomes empty
     * @param singleEntry any
     * @param fields      {@code null} becomes empty
     * @param identities  {@code null} becomes empty
     * @param aggregates  {@code null} becomes empty
     * @param parts       {@code null} becomes empty
     * @param conventionRoles roles the conventions give the type, e.g. by the rules of the profile; {@code null}
     *                    becomes empty
     */
    public CorrectionFacts {
        Objects.requireNonNull(type, "type");
        codeRoles = codeRoles == null ? List.of() : List.copyOf(codeRoles);
        fields = Collections.unmodifiableSortedMap(fields == null ? new TreeMap<>() : new TreeMap<>(fields));
        identities = Collections.unmodifiableSortedSet(identities == null ? new TreeSet<>()
            : new TreeSet<>(identities));
        aggregates = Collections.unmodifiableSortedSet(aggregates == null ? new TreeSet<>()
            : new TreeSet<>(aggregates));
        parts = parts == null ? Set.of() : Set.copyOf(parts);
        conventionRoles = conventionRoles == null ? List.of() : List.copyOf(conventionRoles);
    }

    /**
     * Creates the facts without roles of the conventions.
     *
     * @param type        the type
     * @param known       whether the model knows it
     * @param codeRoles   roles from the code
     * @param singleEntry whether the file has a single assignment of it
     * @param fields      its fields
     * @param identities  the identities of the application
     * @param aggregates  the aggregate roots of the application
     * @param parts       the declared parts
     */
    public CorrectionFacts(final TypeRef type, final boolean known, final List<Role> codeRoles,
            final boolean singleEntry, final SortedMap<String, TypeRef> fields, final SortedSet<TypeRef> identities,
            final SortedSet<TypeRef> aggregates, final Set<String> parts) {
        this(type, known, codeRoles, singleEntry, fields, identities, aggregates, parts, null);
    }
}
