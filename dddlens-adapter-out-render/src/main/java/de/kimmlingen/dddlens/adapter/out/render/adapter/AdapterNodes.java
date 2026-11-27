package de.kimmlingen.dddlens.adapter.out.render.adapter;

import de.kimmlingen.dddlens.adapter.out.render.adapter.AdapterGraph.Node;
import de.kimmlingen.dddlens.domain.adapter.AdapterType;
import de.kimmlingen.dddlens.domain.adapter.MapperInfo;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Turns the types of the adapter model into boxes: style and stereotype from the role of the type, fields and
 * operations as text lines.
 */
final class AdapterNodes {

    private static final Set<String> DATA_CLASSIFIERS = Set.of("DC", "VO", "I", "AR", "E", "RM", "APM", "ND", "DE");

    private static final Set<String> SERVICE_CLASSIFIERS = Set.of("AS", "OS", "R", "QH", "DS", "PP", "SP", "PT");

    private final ArchitectureModel model;

    private final Map<TypeRef, AdapterType> types;

    /**
     * Mapping drawn as an edge.
     *
     * @param source type mapped from
     * @param target type mapped to
     * @param mapper simple name of the mapper
     */
    record Mapping(TypeRef source, TypeRef target, String mapper) {
    }

    /**
     * Creates the helper.
     *
     * @param model the model with roles and adapters
     */
    AdapterNodes(final ArchitectureModel model) {
        this.model = model;
        this.types = model.adapters().typesByRef();
    }

    /**
     * Returns the structure of a type.
     *
     * @param type the type
     * @return the structure, empty if the type is not on the class path
     */
    Optional<AdapterType> type(final TypeRef type) {
        return Optional.ofNullable(types.get(type));
    }

    /**
     * Returns the roles of a type.
     *
     * @param type the type
     * @return the roles, possibly empty
     */
    ResolvedRoles roles(final TypeRef type) {
        return model.rolesOf(type);
    }

    /**
     * Returns the displayed name of a type.
     *
     * @param type the type
     * @return the simple name; for nested types the name of the inner type
     */
    String name(final TypeRef type) {
        final AdapterType known = types.get(type);
        return known != null ? known.simpleName() : lastSegment(type);
    }

    /**
     * Returns the name of a type after the last package or outer type.
     *
     * @param type the type
     * @return the last segment of the binary name
     */
    static String lastSegment(final TypeRef type) {
        final String name = type.qualifiedName();
        return name.substring(Math.max(name.lastIndexOf('.'), name.lastIndexOf('$')) + 1);
    }

    /**
     * Checks whether a type is an API model of the application.
     *
     * @param type the type
     * @return {@code true} for a type in the package of the API models
     */
    boolean apiModel(final TypeRef type) {
        final AdapterType known = types.get(type);
        return known != null && known.apiModel();
    }

    /**
     * Checks whether a type is a model of a partner interface: it has no role of the application and is no client.
     *
     * @param type the type
     * @return {@code true} for a partner model
     */
    boolean partnerModel(final TypeRef type) {
        final AdapterType known = types.get(type);
        return roles(type).isEmpty() && (known == null || !known.client());
    }

    /**
     * Creates the box of a type styled by its role: data types show their fields, services and ports their
     * operations.
     *
     * @param type the type
     * @return the box
     */
    Node roleNode(final TypeRef type) {
        final String[] style = style(type);
        final List<String> fields = DATA_CLASSIFIERS.contains(style[0]) ? fieldLines(type, false) : List.of();
        final List<String> methods = SERVICE_CLASSIFIERS.contains(style[0]) ? operationLines(type) : List.of();
        return new Node(type.qualifiedName(), name(type), style[0], style[1], fields, methods);
    }

    /**
     * Creates the box of an API model or of a model of a partner interface.
     *
     * @param type the model
     * @return the box with fields or enum values
     */
    Node modelNode(final TypeRef type) {
        final AdapterType known = types.get(type);
        if (known != null && known.enumType()) {
            return new Node(type.qualifiedName(), name(type), "AM", "ApiEnum", known.enumValues());
        }
        return new Node(type.qualifiedName(), name(type), "AM", "ApiModel", fieldLines(type, true));
    }

    /**
     * Returns the operations of a type as text lines.
     *
     * @param type the type
     * @return one line per operation, each once; empty if the type is not on the class path
     */
    List<String> operationLines(final TypeRef type) {
        final AdapterType known = types.get(type);
        return known == null ? List.of() : lines(known.operations());
    }

    /**
     * Writes operations as text lines.
     *
     * @param operations the operations
     * @return one line per operation, each once
     */
    static List<String> lines(final List<Operation> operations) {
        return operations.stream()
            .map(operation -> "+ " + operation.returnType() + " " + operation.name()
                + operation.parameters().stream()
                    .map(parameter -> parameter.name() != null && parameter.simple()
                        ? parameter.name() + ": " + parameter.type() : parameter.type())
                    .collect(Collectors.joining(", ", "(", ")")))
            .distinct()
            .toList();
    }

    /**
     * Collects the mappings of mappers and of the mappers they delegate to.
     *
     * @param roots mappers to start with
     * @return the mappings in order of discovery, each once
     */
    List<Mapping> mappings(final List<TypeRef> roots) {
        final Map<TypeRef, MapperInfo> all = new LinkedHashMap<>();
        final Deque<TypeRef> open = new ArrayDeque<>(roots);
        while (!open.isEmpty()) {
            final TypeRef mapper = open.pop();
            final Optional<MapperInfo> info = model.adapters().mapper(mapper);
            if (info.isEmpty() || all.putIfAbsent(mapper, info.get()) != null) {
                continue;
            }
            open.addAll(info.get().uses());
        }
        final Set<Mapping> result = new LinkedHashSet<>();
        all.values().forEach(mapper -> mapper.mappings()
            .forEach(mapping -> result.add(new Mapping(mapping.source(), mapping.target(), mapper.simpleName()))));
        return new ArrayList<>(result);
    }

    private List<String> fieldLines(final TypeRef type, final boolean withSynthetic) {
        final AdapterType known = types.get(type);
        if (known == null) {
            return List.of();
        }
        return known.fields().stream()
            .filter(field -> withSynthetic || !field.synthetic())
            .map(field -> field.name() + ": " + field.type())
            .toList();
    }

    private String[] style(final TypeRef type) {
        final AdapterType known = types.get(type);
        if (known != null && known.enumType()) {
            return new String[] {"V", "Enum"};
        }
        final ResolvedRoles roles = roles(type);
        final Optional<ResolvedRole> ddd = roles.dddRole();
        if (ddd.isPresent()) {
            return dddStyle(ddd.get());
        }
        return roles.hexagonalRole().map(role -> hexagonalStyle(role.role())).orElse(new String[] {"ND", "Dto"});
    }

    private static String[] dddStyle(final ResolvedRole role) {
        return switch (role.role()) {
            case AGGREGATE_ROOT -> new String[] {"AR", "AggregateRoot"};
            case ENTITY -> new String[] {"E", "Entity"};
            case IDENTITY -> new String[] {"I", "Identity"};
            case VALUE_OBJECT -> new String[] {"VO", "ValueObject"};
            case DOMAIN_SERVICE -> new String[] {"DS", "DomainService"};
            case REPOSITORY -> new String[] {"R", "Repository"};
            case APPLICATION_SERVICE -> new String[] {"AS", "ApplicationService"};
            case OUTBOUND_SERVICE -> new String[] {"OS", "OutboundService"};
            case QUERY_HANDLER -> new String[] {"QH", "QueryHandler"};
            case READ_MODEL -> new String[] {"RM", "ReadModel"};
            case APPLICATION_MODEL -> new String[] {"APM", "ApplicationModel"};
            case DOMAIN_EVENT -> new String[] {"DE", "DomainEvent"};
            case DOMAIN_COMMAND -> new String[] {"DC", role.details().query() ? "Query" : "DomainCommand"};
            default -> new String[] {"ND", "Dto"};
        };
    }

    private static String[] hexagonalStyle(final Role role) {
        return switch (role) {
            case PRIMARY_PORT -> new String[] {"PP", "PrimaryPort"};
            case SECONDARY_PORT -> new String[] {"SP", "SecondaryPort"};
            case PORT -> new String[] {"PT", "Port"};
            case PRIMARY_ADAPTER -> new String[] {"PA", "PrimaryAdapter"};
            case SECONDARY_ADAPTER -> new String[] {"SA", "SecondaryAdapter"};
            default -> new String[] {"ND", "Dto"};
        };
    }
}
