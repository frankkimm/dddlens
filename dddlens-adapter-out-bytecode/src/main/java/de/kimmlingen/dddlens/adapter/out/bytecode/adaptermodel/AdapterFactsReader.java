package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel;

import de.kimmlingen.dddlens.application.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.AdapterType;
import de.kimmlingen.dddlens.domain.adapter.AdapterType.TypeField;
import de.kimmlingen.dddlens.domain.adapter.Direction;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo.ServiceCall;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo.SignatureType;
import de.kimmlingen.dddlens.domain.adapter.MapperInfo;
import de.kimmlingen.dddlens.domain.adapter.MapperInfo.TypeMapping;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.Operation.Parameter;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientStyle;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.Collaborator;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.MapperUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ModelUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.RepositoryUse;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.CollectionTable;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EmbeddedKey;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EntityMember;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EntityPart;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.MemberKind;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.bytebuddy.description.annotation.AnnotationDescription;
import net.bytebuddy.description.field.FieldDescription;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.method.ParameterDescription;
import net.bytebuddy.description.type.TypeDefinition;
import net.bytebuddy.description.type.TypeDescription;

/**
 * Reads the adapters at the edges of an application from its class files: which classes are inbound and outbound
 * adapters, what they offer, call and use, how persistence types are mapped to tables and what the mappers map.
 * The result contains facts only; how they are drawn is decided elsewhere.
 */
final class AdapterFactsReader {

    private static final String JPA = "jakarta.persistence.";

    private static final Set<String> PANACHE_REPOSITORIES = Set.of(
        "io.quarkus.hibernate.orm.panache.PanacheRepositoryBase",
        "io.quarkus.hibernate.orm.panache.PanacheRepository");

    private static final String REST_CLIENT = "org.eclipse.microprofile.rest.client.inject.RegisterRestClient";

    private final AdapterTypes types;
    private final MapperMappings mappings;
    private final DddlensConfiguration configuration;
    private final Set<TypeRef> known;
    private final List<Path> entries;
    private final boolean configured;
    private final WebEndpoints web;
    private final HttpClients http;
    private final MessageChannels messaging;

    private final Map<String, AdapterType> structures = new LinkedHashMap<>();
    private final Map<String, PersistenceEntity> entities = new LinkedHashMap<>();
    private final Map<String, MapperInfo> mappers = new LinkedHashMap<>();
    private final Map<String, TypeDescription> entitiesByTable = new LinkedHashMap<>();

    /**
     * Creates the reader.
     *
     * @param code          class files of the application
     * @param configuration configuration; without section {@code adapters} only the interfaces of the system are
     *                      read: controllers, clients, channels and the database
     * @param model         model with the roles of the types
     * @param entries       analysed entries, searched for resources such as XML mappers
     */
    AdapterFactsReader(final CodeTypes code, final DddlensConfiguration configuration, final ArchitectureModel model,
            final List<Path> entries) {
        final String base = configuration.basePackage();
        this.configured = configuration.adapters() != null;
        this.types = new AdapterTypes(code, base, configured ? pattern(base, configuration.adapters()
            .apiModelPackage()) : null, model);
        this.mappings = new MapperMappings(types);
        this.configuration = configuration;
        this.known = code.types().keySet().stream().map(TypeRef::of)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        this.entries = List.copyOf(entries);
        final CallSiteCache calls = new CallSiteCache(code);
        this.web = new WebEndpoints(code);
        this.http = new HttpClients(code, web, calls);
        this.messaging = new MessageChannels(code, calls);
    }

    /**
     * Reads all adapter information.
     *
     * @return the adapter information without foreign keys
     */
    AdapterModel read() {
        final String base = configuration.basePackage();
        if (configured) {
            types.code().types().values().stream()
                .filter(type -> AdapterTypes.annotation(type, JPA + "Entity").isPresent())
                .forEach(type -> entitiesByTable.put(tableName(type), type));
            entitiesByTable.values().forEach(this::entity);
        }

        final Map<String, TypeDescription> inboundTypes = new java.util.TreeMap<>();
        final Set<String> excluded = new java.util.HashSet<>();
        if (configured) {
            final DddlensConfiguration.AdaptersConfig adapters = configuration.adapters();
            adapters.inExclude().stream().map(name -> configuration.resolveType(name, known).qualifiedName())
                .forEach(excluded::add);
            if (adapters.inPackage() != null) {
                inboundAdapters(pattern(base, adapters.inPackage()), excluded)
                    .forEach(adapter -> inboundTypes.put(adapter.getName(), adapter));
            }
        }
        final Map<String, List<MessageChannel>> received = new LinkedHashMap<>();
        for (final TypeDescription type : types.code().types().values()) {
            if (excluded.contains(type.getName()) || type.isInterface() || type.isAbstract()) {
                continue;
            }
            final List<MessageChannel> channels = messaging.received(type);
            if (!channels.isEmpty()) {
                received.put(type.getName(), channels);
            }
            if (WebEndpoints.controller(type) || !channels.isEmpty()) {
                inboundTypes.putIfAbsent(type.getName(), type);
            }
        }
        final List<InboundAdapterInfo> inbound = new ArrayList<>();
        inboundTypes.values().forEach(adapter -> inbound.add(inbound(adapter,
            received.getOrDefault(adapter.getName(), List.of()))));

        final List<OutboundAdapterInfo> outbound = new ArrayList<>();
        if (configured && configuration.adapters().outPackage() != null
            && configuration.adapters().portPackage() != null) {
            final PackagePattern outPackage = pattern(base, configuration.adapters().outPackage());
            final PackagePattern portPackage = pattern(base, configuration.adapters().portPackage());
            outboundAdapters(outPackage, portPackage)
                .forEach(adapter -> outbound.add(outbound(adapter, outPackage, portPackage)));
        }
        final Set<TypeRef> usedByAdapters = new java.util.HashSet<>();
        outbound.forEach(adapter -> adapter.collaborators().stream().filter(ClientUse.class::isInstance)
            .map(ClientUse.class::cast).forEach(client -> usedByAdapters.add(client.client())));
        final List<ClientUse> clients = new ArrayList<>();
        final List<MessageChannel> sent = new ArrayList<>();
        for (final TypeDescription type : types.code().types().values()) {
            if (HttpClients.feign(type) && !usedByAdapters.contains(TypeRef.of(type.getName()))) {
                clients.add(client(type));
            }
            http.programmatic(type).ifPresent(clients::add);
            sent.addAll(messaging.sent(type));
        }
        return new AdapterModel(new TreeSet<>(known), new ArrayList<>(structures.values()), inbound, outbound,
            new ArrayList<>(entities.values()), List.of(), new ArrayList<>(mappers.values()), clients,
            sent.stream().distinct().toList(), new DatabaseAccess(types.code()).read(entries).orElse(null));
    }

    // ---------------------------------------------------------------------------------------------- inbound

    private List<TypeDescription> inboundAdapters(final PackagePattern adapterPackage, final Set<String> excluded) {
        return types.code().types().values().stream()
            .filter(type -> adapterPackage.matches(AdapterTypes.packageName(type)))
            .filter(type -> !type.isInterface() && !type.isAbstract() && !type.isEnum() && !type.isRecord())
            .filter(type -> !excluded.contains(type.getName()))
            .filter(type -> types.roles(type).has(Role.PRIMARY_ADAPTER) || !services(type).isEmpty())
            .sorted(Comparator.comparing(TypeDescription::getName))
            .toList();
    }

    private InboundAdapterInfo inbound(final TypeDescription adapter, final List<MessageChannel> received) {
        final List<TypeRef> apis = new ArrayList<>();
        final Set<String> offeredEndpoints = new java.util.HashSet<>();
        final String ownPath = HttpEndpoints.path(adapter).orElse(null);
        if (configured) {
            for (final TypeDescription.Generic api : adapter.getInterfaces()) {
                final TypeDescription erasure = api.asErasure();
                if (types.own(erasure)) {
                    final TypeDescription described = types.code().describe(erasure.getName()).orElse(erasure);
                    apis.add(structure(described));
                    operations(described, typePath(described)).stream()
                        .map(operation -> ownPath == null ? operation : operation.withTypePath(ownPath))
                        .map(Operation::http).filter(java.util.Objects::nonNull)
                        .forEach(endpoint -> offeredEndpoints.add(endpoint.method() + " " + endpoint.path()));
                }
            }
        }
        final List<Operation> endpoints = web.endpoints(adapter).stream()
            .filter(operation -> !offeredEndpoints.contains(operation.http().method() + " "
                + operation.http().path()))
            .toList();
        final List<ServiceCall> calls = new ArrayList<>();
        for (final TypeDescription service : services(adapter)) {
            calls.add(new ServiceCall(structure(service), signature(service)));
        }
        final Set<TypeRef> requestModels = new LinkedHashSet<>();
        for (final MethodDescription method : adapter.getDeclaredMethods()) {
            if (!method.isMethod() || method.isStatic() || !method.isPublic() || method.isSynthetic()) {
                continue;
            }
            for (final ParameterDescription parameter : method.getParameters()) {
                types.ownTypes(parameter.getType()).stream().filter(types::apiModel)
                    .forEach(model -> requestModels.add(structure(model)));
            }
        }
        final List<TypeRef> adapterMappers = !configured ? List.of() : types.code().instanceFields(adapter).stream()
            .map(AdapterFactsReader::fieldTypeName).filter(java.util.Objects::nonNull)
            .map(name -> types.code().describe(name).orElse(null))
            .filter(type -> type != null && mappings.mapper(type))
            .map(this::mapper)
            .toList();
        return new InboundAdapterInfo(structure(adapter), apis, calls, new ArrayList<>(requestModels), adapterMappers,
            ownPath, endpoints, null, received);
    }

    /**
     * Name of the erased type of a field; {@code null} if the type is outside the class path, e.g. of a build tool.
     */
    private static String fieldTypeName(final FieldDescription field) {
        try {
            return field.getType().asErasure().getName();
        } catch (final RuntimeException e) {
            return null;
        }
    }

    private List<TypeDescription> services(final TypeDescription adapter) {
        final List<TypeDescription> result = new ArrayList<>();
        for (final FieldDescription field : types.code().instanceFields(adapter)) {
            final TypeDescription type;
            try {
                type = field.getType().asErasure();
            } catch (final RuntimeException e) {
                // A field of a type outside the class path, e.g. of a build tool, is no service of the application.
                continue;
            }
            if (types.own(type)) {
                final ResolvedRoles roles = types.roles(type);
                if (roles.has(Role.APPLICATION_SERVICE) || roles.has(Role.PRIMARY_PORT)) {
                    result.add(types.code().find(type.getName()).orElse(type));
                }
            }
        }
        return result;
    }

    private List<SignatureType> signature(final TypeDescription service) {
        final List<SignatureType> signature = new ArrayList<>();
        for (final MethodDescription method : service.getDeclaredMethods()) {
            if (!method.isMethod() || method.isStatic() || !method.isPublic() || method.isSynthetic()
                || method.isBridge()) {
                continue;
            }
            for (final ParameterDescription parameter : method.getParameters()) {
                types.ownTypes(parameter.getType())
                    .forEach(input -> signature.add(new SignatureType(Direction.INPUT, structure(input))));
            }
            types.ownTypes(method.getReturnType())
                .forEach(result -> signature.add(new SignatureType(Direction.OUTPUT, structure(result))));
        }
        return signature;
    }

    // --------------------------------------------------------------------------------------------- outbound

    private List<TypeDescription> outboundAdapters(final PackagePattern adapterPackage,
            final PackagePattern portPackage) {
        return types.code().types().values().stream()
            .filter(type -> adapterPackage.matches(AdapterTypes.packageName(type)))
            .filter(type -> !type.isInterface() && !type.isAbstract())
            .filter(type -> !ports(type, portPackage).isEmpty())
            .sorted(Comparator.comparing(TypeDescription::getName))
            .toList();
    }

    private OutboundAdapterInfo outbound(final TypeDescription adapter, final PackagePattern adapterPackage,
            final PackagePattern portPackage) {
        final List<TypeRef> ports = ports(adapter, portPackage).stream().map(this::structure).toList();
        final List<Collaborator> collaborators = new ArrayList<>();
        for (final FieldDescription field : types.code().instanceFields(adapter)) {
            final String name = fieldTypeName(field);
            final TypeDescription type = name == null ? null : types.code().describe(name).orElse(null);
            if (type == null || !types.own(type)) {
                continue;
            }
            if (restClient(type) || HttpClients.feign(type)) {
                collaborators.add(client(type));
                continue;
            }
            final Optional<TypeDescription> managed = repositoryEntity(type);
            if (managed.isPresent() || ownRepository(type, adapterPackage)) {
                collaborators.add(new RepositoryUse(structure(type), managed.map(this::entity).orElse(null),
                    referencedEntities(type).stream().map(this::entity).toList()));
            } else if (mappings.mapper(type)) {
                collaborators.add(new MapperUse(mapper(type)));
            }
        }
        final List<TypeRef> used = referencedEntities(adapter).stream().map(this::entity).toList();
        return new OutboundAdapterInfo(structure(adapter), implementsGenericPort(adapter, portPackage), ports,
            collaborators, used);
    }

    private ClientUse client(final TypeDescription client) {
        final Optional<HttpClients.Declaration> feign = HttpClients.declaration(client);
        if (feign.isPresent()) {
            return new ClientUse(structure(client), http.feignOperations(client, feign.get()), models(List.of(client)),
                feign.get().url(), feign.get().name() == null ? client.getSimpleName() : feign.get().name(),
                ClientStyle.DECLARATIVE);
        }
        final List<TypeDescription> apis = new ArrayList<>();
        apis.add(client);
        types.code().allSupertypes(client).stream().map(name -> types.code().find(name))
            .flatMap(Optional::stream).forEach(apis::add);
        final Optional<String> clientPath = HttpEndpoints.path(client);
        final List<Operation> operations = new ArrayList<>();
        apis.forEach(api -> operations(api, clientPath.orElseGet(() -> typePath(api))).stream()
            .filter(operation -> !operations.contains(operation))
            .forEach(operations::add));
        return new ClientUse(structure(client), operations, models(apis));
    }

    /**
     * Models of a partner interface in the operations of a client and the interfaces it extends.
     */
    private List<ModelUse> models(final List<TypeDescription> apis) {
        final Set<ModelUse> models = new LinkedHashSet<>();
        for (final TypeDescription api : apis) {
            for (final MethodDescription method : api.getDeclaredMethods()) {
                if (!method.isMethod() || method.isStatic() || method.isSynthetic() || method.isBridge()) {
                    continue;
                }
                method.getParameters().forEach(parameter -> types.ownTypes(parameter.getType()).stream()
                    .filter(this::partnerModel)
                    .forEach(model -> models.add(new ModelUse(structure(model), Direction.INPUT))));
                types.ownTypes(method.getReturnType()).stream().filter(this::partnerModel)
                    .forEach(model -> models.add(new ModelUse(structure(model), Direction.OUTPUT)));
            }
        }
        return new ArrayList<>(models);
    }

    private static boolean restClient(final TypeDescription type) {
        return type.isInterface() && AdapterTypes.annotation(type, REST_CLIENT).isPresent();
    }

    /**
     * Checks whether an own type is a model of a partner interface: it has no role of the application.
     */
    private boolean partnerModel(final TypeDescription type) {
        return types.roles(type).isEmpty() && !restClient(type);
    }

    /**
     * Checks whether an adapter implements a port with type arguments, e.g. {@code ReadPort<OrderId, Order>}.
     */
    private boolean implementsGenericPort(final TypeDescription adapter, final PackagePattern portPackage) {
        try {
            return adapter.getInterfaces().stream()
                .anyMatch(anInterface -> anInterface.getSort() == TypeDefinition.Sort.PARAMETERIZED
                    && types.own(anInterface.asErasure())
                    && portPackage.matches(AdapterTypes.packageName(anInterface.asErasure())));
        } catch (final IllegalStateException e) {
            return false;
        }
    }

    private List<TypeDescription> ports(final TypeDescription adapter, final PackagePattern portPackage) {
        final List<TypeDescription> ports = new ArrayList<>();
        try {
            for (final TypeDescription.Generic anInterface : adapter.getInterfaces()) {
                final TypeDescription erasure = anInterface.asErasure();
                if (types.own(erasure) && portPackage.matches(AdapterTypes.packageName(erasure))) {
                    ports.add(types.code().find(erasure.getName()).orElse(erasure));
                }
            }
        } catch (final IllegalStateException e) {
            // The interface is not on the class path.
        }
        return ports;
    }

    private Optional<TypeDescription> repositoryEntity(final TypeDescription type) {
        try {
            for (final TypeDescription.Generic anInterface : type.getInterfaces()) {
                if (PANACHE_REPOSITORIES.contains(anInterface.asErasure().getName())
                    && anInterface.getSort() == TypeDefinition.Sort.PARAMETERIZED) {
                    final TypeDescription entity = anInterface.getTypeArguments().get(0).asErasure();
                    return Optional.of(types.code().find(entity.getName()).orElse(entity));
                }
            }
        } catch (final IllegalStateException e) {
            // The supertype is not on the class path.
        }
        return Optional.empty();
    }

    /**
     * Checks whether a type is an own repository without Panache, e.g. one with native queries.
     */
    private boolean ownRepository(final TypeDescription type, final PackagePattern adapterPackage) {
        return !type.isInterface() && type.getSimpleName().endsWith("Repository")
            && adapterPackage.matches(AdapterTypes.packageName(type));
    }

    /**
     * Determines the persistence types a class uses: the class name occurs in its bytecode, or the name used in
     * queries follows {@code from} or {@code join} in one of its strings.
     */
    private List<TypeDescription> referencedEntities(final TypeDescription owner) {
        final Optional<byte[]> classFile = types.code().classFile(owner.getName());
        if (classFile.isEmpty()) {
            return List.of();
        }
        final String content = new String(classFile.get(), StandardCharsets.ISO_8859_1);
        return entitiesByTable.values().stream()
            .filter(entity -> Pattern.compile(Pattern.quote(entity.getName().replace('.', '/')) + "(?![\\w$])")
                .matcher(content).find()
                || Pattern.compile("(?i:from|join)\\s+" + Pattern.quote(queryName(entity)) + "(?![\\w$])")
                    .matcher(content).find())
            .toList();
    }

    private static String queryName(final TypeDescription entity) {
        return AdapterTypes.annotation(entity, JPA + "Entity").flatMap(e -> AdapterTypes.text(e, "name"))
            .orElse(entity.getSimpleName());
    }

    // ------------------------------------------------------------------------------------------ persistence

    private TypeRef entity(final TypeDescription entity) {
        final TypeRef ref = TypeRef.of(entity.getName());
        if (entities.containsKey(entity.getName())) {
            return ref;
        }
        final List<EntityMember> members = new ArrayList<>();
        final List<EntityPart> parts = new ArrayList<>();
        for (final FieldDescription field : types.code().instanceFields(entity)) {
            if (AdapterTypes.annotation(field, JPA + "Transient").isPresent()) {
                continue;
            }
            final String type = AdapterTypes.render(field.getType());
            if (AdapterTypes.annotation(field, JPA + "EmbeddedId").isPresent()) {
                members.add(new EntityMember(field.getName(), type, MemberKind.EMBEDDED_KEY, null));
                final TypeDescription key = field.getType().asErasure();
                parts.add(new EmbeddedKey(TypeRef.of(key.getName()), key.getSimpleName(), field.getName(),
                    keyColumns(key)));
                continue;
            }
            final Optional<AnnotationDescription> collection = AdapterTypes.annotation(field,
                JPA + "CollectionTable");
            if (AdapterTypes.annotation(field, JPA + "ElementCollection").isPresent() && collection.isPresent()) {
                final String table = AdapterTypes.text(collection.get(), "name").orElse(field.getName())
                    .toLowerCase(Locale.ROOT);
                members.add(new EntityMember(field.getName(), type, MemberKind.COLLECTION, table));
                final String joinColumn = AdapterTypes.nested(collection.get(), "joinColumns")
                    .flatMap(join -> AdapterTypes.text(join, "name")).orElse(null);
                parts.add(new CollectionTable(table, field.getName(), joinColumn,
                    column(field).orElse(field.getName()), elementType(field)));
                continue;
            }
            final MemberKind kind = AdapterTypes.annotation(field, JPA + "Id").isPresent()
                ? MemberKind.PRIMARY_KEY : MemberKind.COLUMN;
            members.add(new EntityMember(field.getName(), type, kind, column(field).orElse(field.getName())));
        }
        final String table = tableName(entity);
        final TypeDescription owner = entitiesByTable.get(table);
        entities.put(entity.getName(), new PersistenceEntity(ref, entity.getSimpleName(), table,
            owner != null && owner.getName().equals(entity.getName()), members, parts));
        return ref;
    }

    private List<EntityMember> keyColumns(final TypeDescription key) {
        final TypeDescription described = types.code().find(key.getName()).orElse(key);
        return types.code().instanceFields(described).stream()
            .map(field -> new EntityMember(field.getName(), AdapterTypes.render(field.getType()), MemberKind.COLUMN,
                column(field).orElse(field.getName())))
            .toList();
    }

    private static String elementType(final FieldDescription field) {
        final TypeDescription.Generic type = field.getType();
        if (type.getSort() == TypeDefinition.Sort.PARAMETERIZED && !type.getTypeArguments().isEmpty()) {
            return AdapterTypes.render(type.getTypeArguments().get(type.getTypeArguments().size() - 1));
        }
        return AdapterTypes.render(type);
    }

    private static Optional<String> column(final FieldDescription field) {
        return AdapterTypes.annotation(field, JPA + "Column").flatMap(c -> AdapterTypes.text(c, "name"))
            .or(() -> AdapterTypes.annotation(field, JPA + "JoinColumn").flatMap(c -> AdapterTypes.text(c, "name")));
    }

    private static String tableName(final TypeDescription entity) {
        return AdapterTypes.annotation(entity, JPA + "Table").flatMap(t -> AdapterTypes.text(t, "name"))
            .orElse(entity.getSimpleName()).toLowerCase(Locale.ROOT);
    }

    // ---------------------------------------------------------------------------------------------- mappers

    /**
     * Records a mapper with the mappers it delegates to.
     */
    private TypeRef mapper(final TypeDescription root) {
        final Deque<TypeDescription> open = new ArrayDeque<>();
        open.add(root);
        while (!open.isEmpty()) {
            final TypeDescription mapper = open.pop();
            if (mappers.containsKey(mapper.getName())) {
                continue;
            }
            final List<TypeDescription> uses = mappings.uses(mapper);
            final List<TypeMapping> own = mappings.ownMappings(mapper).stream()
                .map(mapping -> new TypeMapping(structure(mapping.source()), structure(mapping.target())))
                .toList();
            mappers.put(mapper.getName(), new MapperInfo(TypeRef.of(mapper.getName()), mapper.getSimpleName(),
                uses.stream().map(type -> TypeRef.of(type.getName())).toList(), own));
            open.addAll(uses);
        }
        return TypeRef.of(root.getName());
    }

    // ------------------------------------------------------------------------------------------- structures

    /**
     * Records the structure of a type and of the own types its fields contain.
     */
    private TypeRef structure(final TypeDescription root) {
        if (!configured) {
            // Without the section adapters only the interfaces of the system are read, not the structures.
            return TypeRef.of(root.getName());
        }
        final Deque<TypeDescription> open = new ArrayDeque<>();
        open.add(root);
        while (!open.isEmpty()) {
            final TypeDescription type = open.pop();
            if (structures.containsKey(type.getName())) {
                continue;
            }
            final Optional<TypeDescription> analysed = types.code().find(type.getName());
            final TypeDescription described = analysed.orElse(type);
            final List<TypeField> fields = new ArrayList<>();
            try {
                for (final FieldDescription field : types.code().instanceFields(described)) {
                    final List<TypeDescription> own = types.ownTypes(field.getType());
                    fields.add(new TypeField(field.getName(), AdapterTypes.render(field.getType()),
                        field.isSynthetic(), own.stream().map(o -> TypeRef.of(o.getName())).toList()));
                    open.addAll(own);
                }
            } catch (final IllegalStateException e) {
                // A supertype or field type is not on the class path; the fields found so far are kept.
            }
            structures.put(type.getName(), new AdapterType(TypeRef.of(type.getName()), type.getSimpleName(),
                analysed.isPresent(), flag(described, TypeDescription::isEnum), flag(described,
                    AdapterFactsReader::restClient), flag(described, types::apiModel), fields, enumValues(described),
                operations(described, typePath(described))));
        }
        return TypeRef.of(root.getName());
    }

    private static boolean flag(final TypeDescription type, final java.util.function.Predicate<TypeDescription> test) {
        try {
            return test.test(type);
        } catch (final IllegalStateException e) {
            return false;
        }
    }

    private static List<String> enumValues(final TypeDescription type) {
        try {
            if (!type.isEnum()) {
                return List.of();
            }
            return type.getDeclaredFields().stream().filter(FieldDescription::isEnum)
                .map(FieldDescription::getName).toList();
        } catch (final IllegalStateException e) {
            return List.of();
        }
    }

    /**
     * HTTP path of a type: its own or that of the nearest supertype that declares one.
     */
    private String typePath(final TypeDescription type) {
        try {
            return HttpEndpoints.typePath(type, List.copyOf(types.code().allSupertypes(type)), types.code()::describe);
        } catch (final IllegalStateException e) {
            return "";
        }
    }

    private static List<Operation> operations(final TypeDescription type, final String typePath) {
        try {
            return type.getDeclaredMethods().stream()
                .filter(method -> method.isMethod() && method.isPublic() && !method.isStatic()
                    && !method.isSynthetic() && !method.isBridge())
                .map(method -> new Operation(method.getName(), AdapterTypes.render(method.getReturnType()),
                    method.getParameters().stream()
                        .map(parameter -> new Parameter(parameter.isNamed() ? parameter.getName() : null,
                            AdapterTypes.render(parameter.getType()), AdapterTypes.basic(parameter.getType())))
                        .toList(),
                    HttpEndpoints.endpoint(method, typePath).orElse(null)))
                .toList();
        } catch (final IllegalStateException e) {
            return List.of();
        }
    }

    private static PackagePattern pattern(final String base, final String pattern) {
        return pattern == null ? null : PackagePattern.relativeTo(base, pattern);
    }
}
