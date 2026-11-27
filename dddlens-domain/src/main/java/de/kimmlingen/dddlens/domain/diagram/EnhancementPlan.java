package de.kimmlingen.dddlens.domain.diagram;

import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.Collections;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Types whose effective DDD role must be woven into copies for rendering: roles from configuration or heuristics.
 * Types with a role from code, enums, application models (no DomainLifeCycles marker) and hexagonal roles are never
 * part of the plan.
 *
 * @param entries effective DDD role per type to weave
 */
public record EnhancementPlan(SortedMap<TypeRef, ResolvedRole> entries) {

    /**
     * Makes the entries unmodifiable.
     *
     * @param entries entries; {@code null} becomes empty
     */
    public EnhancementPlan {
        entries = Collections.unmodifiableSortedMap(entries == null ? new TreeMap<>() : new TreeMap<>(entries));
    }

    /**
     * Derives the plan from a model.
     *
     * @param model the model
     * @return the plan
     */
    public static EnhancementPlan of(final ArchitectureModel model) {
        final SortedMap<TypeRef, ResolvedRole> entries = new TreeMap<>();
        model.roles().forEach((type, roles) -> roles.dddRole()
            .filter(ddd -> !ddd.effective().source().kind().isCode())
            .filter(ddd -> !isEnum(model, type))
            .filter(ddd -> ddd.role() != Role.APPLICATION_MODEL)
            .ifPresent(ddd -> entries.put(type, ddd)));
        return new EnhancementPlan(entries);
    }

    /**
     * Enums are never woven: DomainLifeCycles mirrors them as enums by itself.
     */
    private static boolean isEnum(final ArchitectureModel model, final TypeRef type) {
        final TypeInfo info = model.types().get(type);
        return info != null && info.kind() == TypeKind.ENUM;
    }

    /**
     * Tells whether there is nothing to weave.
     *
     * @return {@code true} if the plan is empty
     */
    public boolean isEmpty() {
        return entries.isEmpty();
    }
}
