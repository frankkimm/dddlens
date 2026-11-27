package de.kimmlingen.dddlens.domain.service;

import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.Scope;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Checks the resolved roles against the structure of the types and derives missing identity fields.
 *
 * <ul>
 * <li>Types in scope without any role: {@link FindingCategory#UNASSIGNED_IN_SCOPE}; enums need no role, because
 * DomainLifeCycles shows them as enums anyway, and exceptions neither, because they are no building block of the
 * model.</li>
 * <li>Aggregate roots and entities need exactly one identity field whose type has the role {@link Role#IDENTITY};
 * without an explicit field, the only field of an identity type is taken. An explicitly named field may also hold a
 * value type of the JDK, such as {@code Long} or {@code UUID}.</li>
 * <li>{@code identityOf} must name an aggregate root with the same identity type.</li>
 * <li>Repositories need a managed aggregate root.</li>
 * <li>No role at all: {@link FindingCategory#NO_ROLES_AT_ALL}.</li>
 * </ul>
 */
public final class ModelValidator {

    private static final Pattern GENERATED_NAME = Pattern.compile(".*\\$\\d+.*|.*package-info|.*module-info");

    /**
     * Result of the validation.
     *
     * @param roles    roles with derived identity fields
     * @param findings findings
     */
    public record Validation(SortedMap<TypeRef, ResolvedRoles> roles, List<Finding> findings) {

        /**
         * Makes the collections unmodifiable.
         *
         * @param roles    roles
         * @param findings findings
         */
        public Validation {
            roles = Collections.unmodifiableSortedMap(new TreeMap<>(roles));
            findings = List.copyOf(findings);
        }
    }

    /** Roots of the exceptions of the JDK. */
    private static final Set<String> THROWABLES = Set.of("java.lang.Throwable", "java.lang.Exception",
        "java.lang.RuntimeException", "java.lang.Error");

    /**
     * Tells whether a type in scope needs a role: enums, exceptions and builders nested in a type do not.
     *
     * @param type  the type
     * @param types the types of the application, to follow the supertypes
     * @return {@code true} if a missing role is a finding
     */
    public static boolean needsRole(final TypeRef type, final Map<TypeRef, TypeInfo> types) {
        final TypeInfo info = types.get(type);
        if (info == null || info.kind() == TypeKind.ENUM
            || type.qualifiedName().contains("$") && type.qualifiedName().endsWith("Builder")) {
            return false;
        }
        final Deque<TypeInfo> open = new ArrayDeque<>(List.of(info));
        final Set<TypeRef> seen = new HashSet<>();
        while (!open.isEmpty()) {
            final TypeInfo current = open.removeFirst();
            if (!seen.add(current.type())) {
                continue;
            }
            for (final TypeRef supertype : current.supertypes()) {
                if (THROWABLES.contains(supertype.qualifiedName())) {
                    return false;
                }
                final TypeInfo known = types.get(supertype);
                if (known != null) {
                    open.addLast(known);
                }
            }
        }
        return true;
    }

    /**
     * Validates the roles.
     *
     * @param types types of the analysed application
     * @param roles resolved roles
     * @param scope scope of the analysis
     * @return roles with derived details and findings
     */
    public Validation validate(final Map<TypeRef, TypeInfo> types, final Map<TypeRef, ResolvedRoles> roles,
            final Scope scope) {
        final SortedMap<TypeRef, ResolvedRoles> result = new TreeMap<>(roles);
        final List<Finding> findings = new ArrayList<>();

        types.keySet().stream().sorted()
            .filter(type -> !GENERATED_NAME.matcher(type.qualifiedName()).matches())
            .filter(scope::requiresRole)
            .filter(type -> needsRole(type, types))
            .filter(type -> !result.containsKey(type) || result.get(type).isEmpty())
            .forEach(type -> findings.add(Finding.of(FindingCategory.UNASSIGNED_IN_SCOPE, type,
                type.qualifiedName())));

        for (final var entry : roles.entrySet()) {
            final ResolvedRole ddd = entry.getValue().ddd();
            if (ddd == null) {
                continue;
            }
            final TypeRef type = entry.getKey();
            switch (ddd.role()) {
                case AGGREGATE_ROOT, ENTITY -> deriveIdentity(type, ddd, types, roles, findings)
                    .ifPresent(resolved -> result.put(type, entry.getValue().withDdd(resolved)));
                case REPOSITORY -> checkRepository(type, ddd, roles, findings);
                default -> {
                    // no structural rule
                }
            }
        }
        checkIdentityOf(types, result, findings);

        if (roles.values().stream().allMatch(ResolvedRoles::isEmpty)) {
            findings.add(Finding.of(FindingCategory.NO_ROLES_AT_ALL, null));
        }
        return new Validation(result, findings);
    }

    private static java.util.Optional<ResolvedRole> deriveIdentity(final TypeRef type, final ResolvedRole role,
            final Map<TypeRef, TypeInfo> types, final Map<TypeRef, ResolvedRoles> roles,
            final List<Finding> findings) {
        final TypeInfo info = types.get(type);
        if (info == null) {
            return java.util.Optional.empty();
        }
        final String explicit = role.details().identityField();
        final List<FieldInfo> candidates = explicit != null
            ? java.util.Optional.ofNullable(declaredField(info, explicit, types)).stream().toList()
            : allFields(info, types).stream().filter(field -> hasRole(roles, field.type(), Role.IDENTITY)).toList();
        if (candidates.size() != 1) {
            findings.add(Finding.of(FindingCategory.MISSING_IDENTITY, type, type.qualifiedName(), role.role().name(),
                candidates.isEmpty() ? "-" : candidates.stream().map(FieldInfo::name)
                    .collect(Collectors.joining(", "))));
            return java.util.Optional.empty();
        }
        final FieldInfo identity = candidates.getFirst();
        // A field named explicitly may hold a value of the JDK, e.g. the generated key of a persistence entity.
        final boolean jdkValue = explicit != null && jdkValue(identity.type());
        if (!jdkValue && !hasRole(roles, identity.type(), Role.IDENTITY)) {
            findings.add(Finding.of(FindingCategory.IDENTITY_NOT_IDENTITY, type, type.qualifiedName(),
                identity.name(), identity.type().qualifiedName()));
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(role.withDetails(role.details().withIdentityField(identity.name())));
    }

    /**
     * A field of a type or of one of its supertypes, e.g. the key declared once in a common superclass of persistence
     * entities.
     */
    private static FieldInfo declaredField(final TypeInfo info, final String name,
            final Map<TypeRef, TypeInfo> types) {
        return allFields(info, types).stream().filter(field -> field.name().equals(name)).findFirst().orElse(null);
    }

    /**
     * The fields of a type and of its known supertypes, nearest first.
     */
    private static List<FieldInfo> allFields(final TypeInfo info, final Map<TypeRef, TypeInfo> types) {
        final List<FieldInfo> fields = new ArrayList<>();
        final Deque<TypeInfo> open = new ArrayDeque<>(List.of(info));
        final Set<TypeRef> seen = new HashSet<>();
        while (!open.isEmpty()) {
            final TypeInfo current = open.removeFirst();
            if (seen.add(current.type())) {
                fields.addAll(current.fields());
                current.supertypes().stream().map(types::get).filter(Objects::nonNull).forEach(open::addLast);
            }
        }
        return fields;
    }

    /**
     * Tells whether a type is a value type of the JDK: a primitive, or a type of {@code java.lang},
     * {@code java.math} or {@code java.time}, or {@code java.util.UUID}.
     */
    static boolean jdkValue(final TypeRef type) {
        final String name = type.qualifiedName();
        return !name.contains(".") || name.startsWith("java.lang.") || name.startsWith("java.math.")
            || name.startsWith("java.time.") || "java.util.UUID".equals(name);
    }

    private static void checkRepository(final TypeRef type, final ResolvedRole role,
            final Map<TypeRef, ResolvedRoles> roles, final List<Finding> findings) {
        final TypeRef aggregate = role.details().aggregate();
        if (aggregate == null || !hasRole(roles, aggregate, Role.AGGREGATE_ROOT)) {
            findings.add(Finding.of(FindingCategory.REPOSITORY_WITHOUT_AGGREGATE, type, type.qualifiedName()));
        }
    }

    private static void checkIdentityOf(final Map<TypeRef, TypeInfo> types, final Map<TypeRef, ResolvedRoles> roles,
            final List<Finding> findings) {
        roles.forEach((type, resolved) -> {
            final ResolvedRole ddd = resolved.ddd();
            if (ddd == null || ddd.role() != Role.AGGREGATE_ROOT || ddd.details().identityOf() == null) {
                return;
            }
            final TypeRef owner = ddd.details().identityOf();
            final ResolvedRoles ownerRoles = roles.get(owner);
            final TypeRef identity = identityType(types, type, ddd);
            final boolean valid = ownerRoles != null && ownerRoles.has(Role.AGGREGATE_ROOT) && identity != null
                && identity.equals(identityType(types, owner, ownerRoles.ddd()));
            if (!valid) {
                findings.add(Finding.of(FindingCategory.INVALID_IDENTITY_OF, type, type.qualifiedName(),
                    owner.qualifiedName(), identity == null ? "-" : identity.qualifiedName()));
            }
        });
    }

    private static TypeRef identityType(final Map<TypeRef, TypeInfo> types, final TypeRef type,
            final ResolvedRole role) {
        final TypeInfo info = types.get(type);
        final String field = role.details().identityField();
        if (info == null || field == null || info.field(field) == null) {
            return null;
        }
        return info.field(field).type();
    }

    private static boolean hasRole(final Map<TypeRef, ResolvedRoles> roles, final TypeRef type, final Role role) {
        final ResolvedRoles resolved = roles.get(type);
        return resolved != null && resolved.has(role);
    }
}
