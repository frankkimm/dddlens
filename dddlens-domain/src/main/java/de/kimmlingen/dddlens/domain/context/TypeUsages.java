package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.CallSite;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Which type of an application uses which other type, read from the structural facts of the model: field types,
 * parameter and return types, called methods, supertypes and their type arguments, and the references in the
 * details of the roles.
 */
public final class TypeUsages {

    private final SortedMap<TypeRef, SortedMap<TypeRef, UsageEvidence.Kind>> uses;

    private TypeUsages(final SortedMap<TypeRef, SortedMap<TypeRef, UsageEvidence.Kind>> uses) {
        this.uses = uses;
    }

    /**
     * Reads the uses between the types of a model; uses of types outside the model are left out.
     *
     * @param model the model
     * @return the uses
     */
    public static TypeUsages of(final ArchitectureModel model) {
        final SortedMap<TypeRef, SortedMap<TypeRef, UsageEvidence.Kind>> uses = new TreeMap<>();
        for (final TypeInfo info : model.types().values()) {
            final SortedMap<TypeRef, UsageEvidence.Kind> target = new TreeMap<>();
            info.supertypes().forEach(type -> add(target, model, info.type(), type, UsageEvidence.Kind.SUPERTYPE));
            info.supertypeArguments().values().forEach(arguments -> arguments.forEach(type -> add(target, model,
                info.type(), type, UsageEvidence.Kind.SUPERTYPE)));
            for (final FieldInfo field : info.fields()) {
                add(target, model, info.type(), field.type(), UsageEvidence.Kind.FIELD);
            }
            for (final MethodInfo method : info.methods()) {
                method.parameterTypes().forEach(type -> add(target, model, info.type(), type,
                    UsageEvidence.Kind.SIGNATURE));
                add(target, model, info.type(), method.returnType(), UsageEvidence.Kind.SIGNATURE);
                for (final CallSite call : method.calls()) {
                    add(target, model, info.type(), call.owner(), UsageEvidence.Kind.CALL);
                }
            }
            final ResolvedRoles roles = model.roles().get(info.type());
            if (roles != null) {
                roles.dddRole().ifPresent(role -> details(target, model, info.type(), role));
                roles.hexagonalRole().ifPresent(role -> details(target, model, info.type(), role));
            }
            uses.put(info.type(), target);
        }
        return new TypeUsages(uses);
    }

    private static void details(final SortedMap<TypeRef, UsageEvidence.Kind> target, final ArchitectureModel model,
            final TypeRef from, final ResolvedRole role) {
        final RoleDetails details = role.details();
        for (final TypeRef type : new TypeRef[] {details.identityOf(), details.valueType(), details.aggregate(),
            details.readModel()}) {
            add(target, model, from, type, UsageEvidence.Kind.DETAIL);
        }
        for (final SortedSet<TypeRef> types : List.of(details.projectionOf(), details.readsFrom(),
            details.writesTo())) {
            if (types != null) {
                types.forEach(type -> add(target, model, from, type, UsageEvidence.Kind.DETAIL));
            }
        }
    }

    private static void add(final Map<TypeRef, UsageEvidence.Kind> target, final ArchitectureModel model,
            final TypeRef from, final TypeRef to, final UsageEvidence.Kind kind) {
        if (to != null && !to.equals(from) && model.types().containsKey(to)) {
            target.putIfAbsent(to, kind);
        }
    }

    /**
     * Returns the types a type uses.
     *
     * @param type the type
     * @return the used types with the first kind of use found, sorted
     */
    public SortedMap<TypeRef, UsageEvidence.Kind> usedBy(final TypeRef type) {
        return Collections.unmodifiableSortedMap(uses.getOrDefault(type, new TreeMap<>()));
    }

    /**
     * Returns the types that use a type.
     *
     * @param type the type
     * @return the using types, sorted
     */
    public SortedSet<TypeRef> usersOf(final TypeRef type) {
        final SortedSet<TypeRef> result = new TreeSet<>();
        uses.forEach((from, targets) -> {
            if (targets.containsKey(type)) {
                result.add(from);
            }
        });
        return result;
    }

    /**
     * Returns all uses.
     *
     * @return used types per using type, sorted
     */
    public SortedMap<TypeRef, SortedMap<TypeRef, UsageEvidence.Kind>> all() {
        return Collections.unmodifiableSortedMap(uses);
    }
}
