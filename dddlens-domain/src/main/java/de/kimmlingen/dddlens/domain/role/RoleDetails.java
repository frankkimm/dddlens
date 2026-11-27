package de.kimmlingen.dddlens.domain.role;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Collections;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Additional data of a role assignment. Unused components are {@code null} or empty.
 *
 * @param identityField identity field of an aggregate root or entity
 * @param identityOf    aggregate whose identity an aggregate root shares (one-to-one extension)
 * @param valueType     value type of an identity
 * @param aggregate     aggregate managed by a repository
 * @param readModel     read model returned by a query handler
 * @param query         {@code true} if a domain command is a query
 * @param projectionOf  aggregates a read model is projected from
 * @param readsFrom     aggregates a port reads
 * @param writesTo      aggregates a port writes
 * @param diagramGroup  detail diagram of a secondary adapter
 */
public record RoleDetails(String identityField, TypeRef identityOf, TypeRef valueType, TypeRef aggregate,
        TypeRef readModel, boolean query, SortedSet<TypeRef> projectionOf, SortedSet<TypeRef> readsFrom,
        SortedSet<TypeRef> writesTo, String diagramGroup) {

    private static final RoleDetails NONE =
        new RoleDetails(null, null, null, null, null, false, null, null, null, null);

    /**
     * Makes the sets unmodifiable.
     *
     * @param identityField identity field
     * @param identityOf    shared identity owner
     * @param valueType     value type of an identity
     * @param aggregate     managed aggregate
     * @param readModel     read model of a query handler
     * @param query         query flag
     * @param projectionOf  projection sources; {@code null} becomes empty
     * @param readsFrom     read aggregates; {@code null} becomes empty
     * @param writesTo      written aggregates; {@code null} becomes empty
     * @param diagramGroup  detail diagram
     */
    public RoleDetails {
        projectionOf = unmodifiable(projectionOf);
        readsFrom = unmodifiable(readsFrom);
        writesTo = unmodifiable(writesTo);
    }

    /**
     * Details without any data.
     *
     * @return the empty details
     */
    public static RoleDetails none() {
        return NONE;
    }

    /**
     * Returns a copy with the given identity field.
     *
     * @param field identity field
     * @return the copy
     */
    public RoleDetails withIdentityField(final String field) {
        return new RoleDetails(field, identityOf, valueType, aggregate, readModel, query, projectionOf, readsFrom,
            writesTo, diagramGroup);
    }

    /**
     * Returns a copy with the given managed aggregate.
     *
     * @param managed managed aggregate
     * @return the copy
     */
    public RoleDetails withAggregate(final TypeRef managed) {
        return new RoleDetails(identityField, identityOf, valueType, managed, readModel, query, projectionOf,
            readsFrom, writesTo, diagramGroup);
    }

    /**
     * Returns a copy with the given value type of an identity.
     *
     * @param value value type
     * @return the copy
     */
    public RoleDetails withValueType(final TypeRef value) {
        return new RoleDetails(identityField, identityOf, value, aggregate, readModel, query, projectionOf,
            readsFrom, writesTo, diagramGroup);
    }

    private static SortedSet<TypeRef> unmodifiable(final SortedSet<TypeRef> set) {
        return Collections.unmodifiableSortedSet(set == null ? new TreeSet<>() : new TreeSet<>(set));
    }
}
