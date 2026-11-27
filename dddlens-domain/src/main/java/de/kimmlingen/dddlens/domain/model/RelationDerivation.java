package de.kimmlingen.dddlens.domain.model;

import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Derives the relations between the types of a model from their structure, their roles and the links declared in the
 * configuration. Only types with a role that are not ignored and lie in the scope take part; the result has a fixed
 * order.
 *
 * <ul>
 * <li>{@link RelationKind#CONTAINS}: field of an aggregate root, entity or value object on an entity or value object,
 * labelled with the field and with its cardinality.</li>
 * <li>{@link RelationKind#IDENTIFIED_BY}: identity field of an aggregate root or entity; an aggregate sharing the
 * identity of another one ({@code identityOf}) without own identity field is identified by the identity of that
 * one.</li>
 * <li>{@link RelationKind#REFERENCES_BY_ID}: field of a domain or application type on the identity of an aggregate,
 * pointing to that aggregate; the aggregate owning an identity is the one that does not share it from another.</li>
 * <li>{@link RelationKind#MANAGES}: repository to its aggregate and to the aggregates in its method signatures.</li>
 * <li>{@link RelationKind#PROCESSES}: command or query to the service, handler or port whose public method takes it,
 * labelled with the method.</li>
 * <li>{@link RelationKind#USES} and {@link RelationKind#PROVIDES}: service or port to the domain and application
 * models among the parameter and return types of its public methods, labelled with the method; {@code USES} also
 * from a service to the services, repositories and ports in its fields, labelled with the field.</li>
 * <li>{@link RelationKind#READS_FROM}, {@link RelationKind#WRITES_TO}, {@link RelationKind#PROJECTED_FROM}: from the
 * links in the role details and in the configuration.</li>
 * <li>{@link RelationKind#IMPLEMENTS}: type to its direct supertype.</li>
 * </ul>
 */
public final class RelationDerivation {

    /** Domain types that hold other domain types as parts. */
    private static final Set<Role> HOLDERS = EnumSet.of(Role.AGGREGATE_ROOT, Role.ENTITY, Role.VALUE_OBJECT);

    /** Domain types that are parts of their holder. */
    private static final Set<Role> PARTS = EnumSet.of(Role.ENTITY, Role.VALUE_OBJECT);

    /** Types whose fields may refer to an aggregate by its identity. */
    private static final Set<Role> REFERRERS = EnumSet.of(Role.AGGREGATE_ROOT, Role.ENTITY, Role.VALUE_OBJECT,
        Role.DOMAIN_EVENT, Role.DOMAIN_COMMAND, Role.READ_MODEL, Role.APPLICATION_MODEL);

    /** Types that take commands and queries. */
    private static final Set<Role> PROCESSORS = EnumSet.of(Role.APPLICATION_SERVICE, Role.DOMAIN_SERVICE,
        Role.QUERY_HANDLER, Role.PRIMARY_PORT);

    /** Services and ports. */
    private static final Set<Role> SERVICES = EnumSet.of(Role.APPLICATION_SERVICE, Role.DOMAIN_SERVICE,
        Role.QUERY_HANDLER, Role.OUTBOUND_SERVICE, Role.REPOSITORY, Role.PORT, Role.PRIMARY_PORT,
        Role.SECONDARY_PORT);

    /** Data handed to and returned by services and ports. */
    private static final Set<Role> MODELS = EnumSet.of(Role.AGGREGATE_ROOT, Role.ENTITY, Role.VALUE_OBJECT,
        Role.IDENTITY, Role.DOMAIN_EVENT, Role.READ_MODEL, Role.APPLICATION_MODEL);

    private static final Pattern TYPE_NAME = Pattern.compile("[\\w$]+(\\.[\\w$]+)+");

    private static final Pattern TYPE_SEPARATORS = Pattern.compile("[<>,\\s?\\[\\]&]+");

    /**
     * Derives the relations of a model.
     *
     * @param model the model with types, roles and scope; its own relations are ignored
     * @param links links declared in the configuration
     * @return the relations in their natural order
     */
    public SortedSet<Relation> derive(final ArchitectureModel model, final ClassLinks links) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(links, "links");
        return new Run(model, links).derive();
    }

    /** One derivation over one model. */
    private static final class Run {

        private final ArchitectureModel model;
        private final ClassLinks links;
        private final SortedSet<Relation> relations = new TreeSet<>();
        private final Map<TypeRef, TypeRef> identityOwners = new TreeMap<>();
        private final Map<TypeRef, String> identityFields = new TreeMap<>();
        private final Map<TypeRef, TypeRef> sharedIdentities = new TreeMap<>();

        Run(final ArchitectureModel model, final ClassLinks links) {
            this.model = model;
            this.links = links;
        }

        SortedSet<Relation> derive() {
            final List<TypeRef> participants = model.roles().keySet().stream().filter(this::takesPart).toList();
            participants.forEach(this::identity);
            for (final TypeRef type : participants) {
                final TypeInfo info = model.types().get(type);
                fields(type, info);
                methods(type, info);
                declaredLinks(type);
                info.supertypes().stream().filter(this::takesPart)
                    .forEach(supertype -> add(type, supertype, RelationKind.IMPLEMENTS, "", Cardinality.ONE));
            }
            return relations;
        }

        /** Adds the identity relation of an aggregate root or entity and remembers the owner of the identity. */
        private void identity(final TypeRef type) {
            final Optional<ResolvedRole> ddd = model.rolesOf(type).dddRole();
            if (ddd.isEmpty() || ddd.get().role() != Role.AGGREGATE_ROOT && ddd.get().role() != Role.ENTITY) {
                return;
            }
            final RoleDetails details = ddd.get().details();
            final TypeRef sharedFrom = details.identityOf() != null ? details.identityOf()
                : links.identityOf().get(type);
            FieldInfo field = identityField(type);
            final boolean own = field != null;
            if (field == null && sharedFrom != null) {
                field = identityField(sharedFrom);
            }
            if (field == null || !takesPart(field.type())) {
                return;
            }
            add(type, field.type(), RelationKind.IDENTIFIED_BY, field.name(), Cardinality.ONE);
            if (own) {
                identityFields.put(type, field.name());
            } else {
                // Without a field of its own every field of the shared identity type is the identity.
                sharedIdentities.put(type, field.type());
            }
            if (ddd.get().role() == Role.AGGREGATE_ROOT && sharedFrom == null) {
                identityOwners.putIfAbsent(field.type(), type);
            } else if (sharedFrom != null && takesPart(sharedFrom)) {
                // Sharing the identity of another aggregate refers to that aggregate.
                add(type, sharedFrom, RelationKind.REFERENCES_BY_ID, field.name(), Cardinality.ONE);
            }
        }

        private FieldInfo identityField(final TypeRef type) {
            final String field = model.rolesOf(type).dddRole().map(role -> role.details().identityField())
                .orElse(null);
            final TypeInfo info = model.types().get(type);
            return field == null || info == null ? null : info.field(field);
        }

        private void fields(final TypeRef type, final TypeInfo info) {
            final Role role = dddRole(type);
            final String identityField = identityFields.get(type);
            final TypeRef sharedIdentity = sharedIdentities.get(type);
            for (final FieldInfo field : info.fields()) {
                final TypeRef target = field.type();
                if (target.equals(type) || !takesPart(target) || field.name().equals(identityField)
                        || target.equals(sharedIdentity)) {
                    continue;
                }
                if (HOLDERS.contains(role) && PARTS.contains(dddRole(target))) {
                    add(type, target, RelationKind.CONTAINS, field.name(), field.cardinality());
                } else if (REFERRERS.contains(role) && identityOwners.containsKey(target)) {
                    add(type, identityOwners.get(target), RelationKind.REFERENCES_BY_ID, field.name(),
                        field.cardinality());
                } else if (isService(type) && isService(target)) {
                    add(type, target, RelationKind.USES, field.name(), Cardinality.ONE);
                }
            }
        }

        private void methods(final TypeRef type, final TypeInfo info) {
            if (!isService(type)) {
                return;
            }
            final ResolvedRoles roles = model.rolesOf(type);
            final boolean repository = roles.has(Role.REPOSITORY);
            final boolean processor = PROCESSORS.stream().anyMatch(roles::has);
            final TypeRef managed = roles.dddRole().map(ddd -> ddd.details().aggregate()).orElse(null);
            if (repository && managed != null && takesPart(managed)) {
                add(type, managed, RelationKind.MANAGES, "", Cardinality.ONE);
            }
            for (final MethodInfo method : info.methods()) {
                if (!method.publicMethod()) {
                    continue;
                }
                for (final TypeRef parameter : method.parameterTypes()) {
                    if (!takesPart(parameter) || parameter.equals(type)) {
                        continue;
                    }
                    final Role parameterRole = dddRole(parameter);
                    if (parameterRole == Role.DOMAIN_COMMAND) {
                        if (processor) {
                            add(parameter, type, RelationKind.PROCESSES, method.name(), Cardinality.ONE);
                        }
                    } else if (repository && parameterRole == Role.AGGREGATE_ROOT) {
                        add(type, parameter, RelationKind.MANAGES, "", Cardinality.ONE);
                    } else if (MODELS.contains(parameterRole)) {
                        add(type, parameter, RelationKind.USES, method.name(), Cardinality.ONE);
                    }
                }
                for (final TypeRef returned : returnedTypes(method)) {
                    if (returned.equals(type)) {
                        continue;
                    }
                    if (repository && dddRole(returned) == Role.AGGREGATE_ROOT) {
                        add(type, returned, RelationKind.MANAGES, "", Cardinality.ONE);
                    } else if (MODELS.contains(dddRole(returned))) {
                        add(type, returned, RelationKind.PROVIDES, method.name(), Cardinality.ONE);
                    }
                }
            }
        }

        /** Types taking part named in the return type, e.g. both types of {@code Map<OrderId, List<Order>>}. */
        private List<TypeRef> returnedTypes(final MethodInfo method) {
            final List<TypeRef> result = new ArrayList<>();
            if (takesPart(method.returnType())) {
                result.add(method.returnType());
            }
            for (final String name : TYPE_SEPARATORS.split(method.declaredReturnType())) {
                if (TYPE_NAME.matcher(name).matches()) {
                    final TypeRef candidate = TypeRef.of(name);
                    if (!result.contains(candidate) && takesPart(candidate)) {
                        result.add(candidate);
                    }
                }
            }
            return result;
        }

        private void declaredLinks(final TypeRef type) {
            final RoleDetails details = model.rolesOf(type).dddRole().map(ResolvedRole::details)
                .orElse(RoleDetails.none());
            link(type, details.projectionOf(), ClassLinks.of(links.projectionOf(), type),
                RelationKind.PROJECTED_FROM);
            link(type, details.readsFrom(), ClassLinks.of(links.readsFrom(), type), RelationKind.READS_FROM);
            link(type, details.writesTo(), ClassLinks.of(links.writesTo(), type), RelationKind.WRITES_TO);
        }

        private void link(final TypeRef type, final Set<TypeRef> fromRole, final Set<TypeRef> fromConfiguration,
                final RelationKind kind) {
            final SortedSet<TypeRef> targets = new TreeSet<>(fromRole);
            targets.addAll(fromConfiguration);
            targets.stream().filter(this::takesPart).filter(target -> !target.equals(type))
                .forEach(target -> add(type, target, kind, "", Cardinality.ONE));
        }

        private void add(final TypeRef from, final TypeRef to, final RelationKind kind, final String label,
                final Cardinality cardinality) {
            relations.add(new Relation(from, to, kind, label, cardinality));
        }

        private boolean isService(final TypeRef type) {
            return SERVICES.stream().anyMatch(model.rolesOf(type)::has);
        }

        private Role dddRole(final TypeRef type) {
            return model.rolesOf(type).dddRole().map(ResolvedRole::role).orElse(null);
        }

        /** Tells whether a type takes part in relations: it has a role, is not ignored and lies in the scope. */
        private boolean takesPart(final TypeRef type) {
            final Scope scope = model.scope();
            return model.types().containsKey(type) && !model.rolesOf(type).isEmpty() && !scope.isIgnored(type)
                && (scope.packages().isEmpty() || scope.requiresRole(type));
        }
    }
}
