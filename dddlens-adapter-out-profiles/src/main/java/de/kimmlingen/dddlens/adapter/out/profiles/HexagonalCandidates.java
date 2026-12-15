package de.kimmlingen.dddlens.adapter.out.profiles;

import de.kimmlingen.dddlens.adapter.out.profiles.PackageSegments.Area;
import de.kimmlingen.dddlens.domain.analysis.AdapterStructure;
import de.kimmlingen.dddlens.domain.analysis.Evidence;
import de.kimmlingen.dddlens.domain.analysis.EvidenceKind;
import de.kimmlingen.dddlens.domain.analysis.RoleCandidate;
import de.kimmlingen.dddlens.domain.analysis.TypeFacts;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * Building blocks of the hexagonal profiles: recognises domain types, ports, use cases, commands and adapters of an
 * application once, so that both profiles name the same types the same way and differ only in the roles they give.
 */
public final class HexagonalCandidates {

    /** Endings of inbound ports. */
    public static final String USE_CASE = "UseCase";

    private static final List<String> READ_MODEL_SUFFIXES = List.of("Projection", "View", "ReadModel");

    private static final List<String> READING_PORT_WORDS = List.of("Query", "Read", "Finder", "Lookup", "Search");

    private static final List<String> HELPER_SUFFIXES = List.of("Builder", "Constants", "Utils", "Util", "Helper");

    private final TypeFacts facts;
    private final SignatureFacts signatures;
    private final SortedMap<TypeRef, String> packages = new TreeMap<>();
    private final SortedSet<TypeRef> domain = new TreeSet<>();
    private final SortedSet<TypeRef> application = new TreeSet<>();
    private final SortedSet<TypeRef> adapters = new TreeSet<>();
    private final SortedSet<TypeRef> technical = new TreeSet<>();
    private final SortedSet<TypeRef> identities = new TreeSet<>();
    private final SortedMap<TypeRef, FieldInfo> identityFields = new TreeMap<>();
    private final SortedSet<TypeRef> aggregates = new TreeSet<>();
    private final SortedSet<TypeRef> entities = new TreeSet<>();
    private final SortedMap<TypeRef, TypeRef> repositories = new TreeMap<>();
    private final SortedMap<TypeRef, TypeRef> persistedBy = new TreeMap<>();
    private final SortedSet<TypeRef> inboundPorts = new TreeSet<>();
    private final SortedSet<TypeRef> outboundPorts = new TreeSet<>();
    private final TechnologyHints hints;
    private final SortedSet<TypeRef> useCaseImplementations = new TreeSet<>();
    private final SortedMap<TypeRef, Boolean> commands = new TreeMap<>();
    private final SortedSet<TypeRef> applicationServices = new TreeSet<>();
    private final SortedSet<TypeRef> primaryAdapters = new TreeSet<>();
    private final SortedSet<TypeRef> secondaryAdapters = new TreeSet<>();
    private final SortedSet<TypeRef> outsideAdapters = new TreeSet<>();

    /**
     * Recognises the building blocks.
     *
     * @param facts the types of the application
     */
    public HexagonalCandidates(final TypeFacts facts) {
        this(facts, TechnologyHints.NONE);
    }

    /**
     * Recognises the building blocks with what the technologies of the run name.
     *
     * @param facts the types of the application
     * @param hints what the technologies name
     */
    public HexagonalCandidates(final TypeFacts facts, final TechnologyHints hints) {
        this.facts = facts;
        this.hints = hints == null ? TechnologyHints.NONE : hints;
        this.signatures = new SignatureFacts(facts, this.hints);
        facts.types().keySet().stream().filter(facts::inBase).forEach(type -> {
            final String relative = facts.relativePackage(type);
            packages.put(type, relative);
            final Area area = PackageSegments.area(relative);
            if (area != Area.ADAPTER && technical(type, relative)) {
                if (area != Area.OTHER) {
                    technical.add(type);
                }
                return;
            }
            switch (area) {
                case DOMAIN -> domain.add(type);
                case APPLICATION -> application.add(type);
                case ADAPTER -> adapters.add(type);
                default -> {
                    // Packages named after business concepts only (order, customer) hold the domain if their types
                    // carry DDD markers or roles from the code; otherwise the Maven module of the type may tell the
                    // layer.
                    if (OwnMarkers.of(facts, hints, type).isPresent() || facts.codeRoles().contains(type)) {
                        domain.add(type);
                    } else {
                        facts.moduleLayer(type).ifPresent(layer -> {
                            switch (layer) {
                                case DOMAIN -> domain.add(type);
                                case APPLICATION -> application.add(type);
                                case INBOUND_ADAPTER, OUTBOUND_ADAPTER -> adapters.add(type);
                                default -> {
                                    // Configuration and undetermined modules give no hint.
                                }
                            }
                        });
                    }
                }
            }
        });
        recogniseDomain();
        recognisePorts();
        recogniseApplication();
        recogniseAdapters();
    }

    /**
     * Tells whether a type is technical and needs no role: an annotation, an exception, a mapper, or a type in a
     * package of transfer objects, errors, utilities or mappers. Commands and queries in a package of transfer
     * objects are no technical types.
     */
    private boolean technical(final TypeRef type, final String relative) {
        final TypeInfo info = facts.info(type);
        final String name = simpleName(type);
        if (info.kind() == TypeKind.ANNOTATION || exception(type) || name.endsWith("Mapper")
            || name.endsWith("MapperImpl") || OwnMarkers.isMarker(facts, hints, type)) {
            return true;
        }
        return PackageSegments.has(relative, PackageSegments.TECHNICAL) && !name.endsWith("Command")
            && !name.endsWith("Query");
    }

    private void recogniseDomain() {
        // An identity is a record ending with Id, or a class of a single value written as such, e.g. with Lombok.
        domain.stream().filter(type -> simpleName(type).endsWith("Id") && (kind(type) == TypeKind.RECORD
            || kind(type) == TypeKind.CLASS && facts.info(type).fields().size() == 1)).forEach(identities::add);
        for (final TypeRef type : domain) {
            final TypeInfo info = facts.info(type);
            // An event names the identity of the aggregate it reports on, it has none of its own.
            if (identities.contains(type) || !isDataOrClass(info.kind()) || isEvent(type)) {
                continue;
            }
            SignatureFacts.identityField(info, identities).ifPresent(field -> identityFields.put(type, field));
        }
        for (final TypeRef holder : identityFields.keySet()) {
            final boolean held = identityFields.keySet().stream().filter(other -> !other.equals(holder))
                .anyMatch(other -> SignatureFacts.hasFieldOf(facts.info(other), Set.of(holder)));
            (held ? entities : aggregates).add(holder);
        }
        // Own markers name aggregates and entities directly; a marked entity that a repository stores is an
        // aggregate.
        final SortedSet<TypeRef> markedEntities = new TreeSet<>();
        for (final TypeRef type : domain) {
            OwnMarkers.of(facts, hints, type).ifPresent(marker -> {
                if (marker.role() == Role.AGGREGATE_ROOT) {
                    entities.remove(type);
                    aggregates.add(type);
                } else if (marker.role() == Role.ENTITY && !aggregates.contains(type)) {
                    markedEntities.add(type);
                }
            });
        }
        final SortedSet<TypeRef> stored = new TreeSet<>(aggregates);
        stored.addAll(markedEntities);
        for (final TypeRef candidate : domainOrApplicationInterfaces()) {
            final TypeInfo port = facts.info(candidate);
            final boolean named = simpleName(candidate).endsWith("Repository");
            for (final TypeRef aggregate : stored) {
                // A repository loads and saves its aggregate; one named so may also only save or only load it.
                if (SignatureFacts.loadsAndSaves(port, aggregate) || named && port.methods().stream().anyMatch(
                    method -> SignatureFacts.takes(method, aggregate) || SignatureFacts.returns(method, aggregate))) {
                    repositories.putIfAbsent(candidate, aggregate);
                    persistedBy.putIfAbsent(aggregate, candidate);
                }
            }
        }
        for (final TypeRef marked : markedEntities) {
            (persistedBy.containsKey(marked) ? aggregates : entities).add(marked);
        }
    }

    private void recognisePorts() {
        for (final TypeRef type : application) {
            final TypeInfo info = facts.info(type);
            if (info.kind() != TypeKind.INTERFACE || repositories.containsKey(type) || inModel(type)) {
                continue;
            }
            final String relative = packages.get(type);
            final boolean inbound = PackageSegments.has(relative, PackageSegments.INBOUND);
            if (simpleName(type).endsWith(USE_CASE) || inbound && SignatureFacts.singleMethod(info)) {
                inboundPorts.add(type);
            } else if (!inbound && (PackageSegments.has(relative, PackageSegments.OUTBOUND)
                || simpleName(type).endsWith("Port") || signatures.subtypes(type).stream().anyMatch(adapters::contains))) {
                // An interface of the inbound side that adapters implement is a callback, no outbound port.
                outboundPorts.add(type);
            }
        }
        for (final TypeRef type : domain) {
            if (kind(type) == TypeKind.INTERFACE && !repositories.containsKey(type)
                && simpleName(type).endsWith("Port")) {
                outboundPorts.add(type);
            }
        }
    }

    private void recogniseApplication() {
        final Set<TypeRef> ports = new TreeSet<>(outboundPorts);
        ports.addAll(repositories.keySet());
        for (final TypeRef type : application) {
            final TypeInfo info = facts.info(type);
            if (!isClass(info.kind())) {
                continue;
            }
            if (inboundPorts.stream().anyMatch(port -> facts.allSupertypes(type).contains(port))) {
                useCaseImplementations.add(type);
            } else if (!inModel(type) && (SignatureFacts.hasFieldOf(info, ports)
                || simpleName(type).endsWith("Service")
                || PackageSegments.has(packages.get(type), PackageSegments.SERVICE) && signatures.stateless(info))) {
                applicationServices.add(type);
            }
        }
        final Set<TypeRef> entryPoints = new TreeSet<>(inboundPorts);
        entryPoints.addAll(applicationServices);
        for (final TypeRef owner : entryPoints) {
            for (final MethodInfo method : facts.info(owner).methods()) {
                if (!method.publicMethod()) {
                    continue;
                }
                for (final TypeRef parameter : method.parameterTypes()) {
                    final String name = application.contains(parameter) ? simpleName(parameter) : "";
                    if (name.endsWith("Command") || name.endsWith("Query")) {
                        commands.put(parameter, name.endsWith("Query"));
                    }
                }
            }
        }
    }

    private void recogniseAdapters() {
        final Set<TypeRef> ports = new TreeSet<>(outboundPorts);
        ports.addAll(repositories.keySet());
        for (final TypeRef type : adapters) {
            final TypeInfo info = facts.info(type);
            if (!isClass(info.kind())) {
                continue;
            }
            final SortedSet<TypeRef> supertypes = facts.allSupertypes(type);
            if (ports.stream().anyMatch(supertypes::contains)) {
                secondaryAdapters.add(type);
            } else if (signatures.inboundAnnotated(info) || SignatureFacts.hasFieldOf(info, inboundPorts)) {
                primaryAdapters.add(type);
            }
        }
        // A concrete class that serves HTTP, by an annotation of its own or of a supertype, is an inbound adapter
        // also outside the packages of the layers, e.g. a REST class in a package resources or controller. Types of
        // domain and application keep their roles.
        for (final TypeRef type : packages.keySet()) {
            final TypeInfo info = facts.info(type);
            if (adapters.contains(type) || domain.contains(type) || application.contains(type)
                || technical.contains(type) || info.kind() != TypeKind.CLASS || !signatures.httpAnnotated(info)) {
                continue;
            }
            primaryAdapters.add(type);
            outsideAdapters.add(type);
        }
    }

    /**
     * Interfaces of domain and application.
     */
    private List<TypeRef> domainOrApplicationInterfaces() {
        final List<TypeRef> result = new ArrayList<>();
        domain.stream().filter(type -> kind(type) == TypeKind.INTERFACE).forEach(result::add);
        application.stream().filter(type -> kind(type) == TypeKind.INTERFACE).forEach(result::add);
        return result;
    }

    /**
     * The types of the application.
     *
     * @return the facts
     */
    public TypeFacts facts() {
        return facts;
    }

    /**
     * The signature facts.
     *
     * @return the facts
     */
    public SignatureFacts signatures() {
        return signatures;
    }

    /**
     * Types in the domain packages.
     *
     * @return the types
     */
    public SortedSet<TypeRef> domain() {
        return domain;
    }

    /**
     * Types in the application packages.
     *
     * @return the types
     */
    public SortedSet<TypeRef> application() {
        return application;
    }

    /**
     * Types in the adapter packages.
     *
     * @return the types
     */
    public SortedSet<TypeRef> adapters() {
        return adapters;
    }

    /**
     * Domain types with an identity that no other such type holds.
     *
     * @return the aggregates
     */
    public SortedSet<TypeRef> aggregates() {
        return aggregates;
    }

    /**
     * Inbound ports: interfaces ending with {@code UseCase} or with one method in an inbound package.
     *
     * @return the ports
     */
    public SortedSet<TypeRef> inboundPorts() {
        return inboundPorts;
    }

    /**
     * Outbound ports other than repositories.
     *
     * @return the ports
     */
    public SortedSet<TypeRef> outboundPorts() {
        return outboundPorts;
    }

    /**
     * Repositories with the aggregate they load and save.
     *
     * @return the repositories
     */
    public SortedMap<TypeRef, TypeRef> repositories() {
        return repositories;
    }

    /**
     * Classes that implement an inbound port.
     *
     * @return the classes
     */
    public SortedSet<TypeRef> useCaseImplementations() {
        return useCaseImplementations;
    }

    /**
     * Primary adapters.
     *
     * @return the adapters
     */
    public SortedSet<TypeRef> primaryAdapters() {
        return primaryAdapters;
    }

    /**
     * Primary adapters outside the packages of the layers: concrete classes that serve HTTP by an annotation of
     * their own or of a supertype.
     *
     * @return the adapters
     */
    public SortedSet<TypeRef> primaryAdaptersOutside() {
        return outsideAdapters;
    }

    /**
     * Secondary adapters.
     *
     * @return the adapters
     */
    public SortedSet<TypeRef> secondaryAdapters() {
        return secondaryAdapters;
    }

    /**
     * Tells whether the domain packages refer to the JDK and the application only.
     *
     * @return {@code true} if every domain type is free of frameworks
     */
    public boolean frameworkFreeDomain() {
        return domain.stream().map(facts::info).allMatch(signatures::frameworkFree);
    }

    /**
     * Patterns of the areas, e.g. {@code domain..}, in the order of the types.
     *
     * @param types the types
     * @return the patterns, without duplicates, sorted
     */
    public List<String> roots(final Collection<TypeRef> types) {
        // A type placed by the hint of its Maven module may lie in the base package itself, which then is the root.
        return types.stream().map(type -> {
            final String root = PackageSegments.root(packages.get(type));
            return root.isEmpty() && facts.moduleLayer(type).isPresent() ? facts.basePackage() + ".." : root;
        }).filter(root -> !root.isEmpty()).distinct().sorted().toList();
    }

    /**
     * Candidates for the domain types: identities, aggregates, entities, events, domain services and values.
     *
     * @param withAggregates {@code false} to leave out identities, aggregates and entities, e.g. for applications
     *                       without domain model, whose records are values
     * @return the candidates by type
     */
    public Map<TypeRef, RoleCandidate> domainCandidates(final boolean withAggregates) {
        final Map<TypeRef, RoleCandidate> result = new LinkedHashMap<>();
        for (final TypeRef type : domain) {
            final TypeInfo info = facts.info(type);
            final List<Evidence> evidence = new ArrayList<>(List.of(packageEvidence(type)));
            final Optional<OwnMarkers.Marker> marker = OwnMarkers.of(facts, hints, type);
            marker.ifPresent(found -> evidence.add(found.evidence()));
            final FieldInfo identityField = identityFields.get(type);
            if (marker.isPresent() && (aggregates.contains(type) || entities.contains(type))
                && identityField == null) {
                if (!withAggregates) {
                    continue;
                }
                final boolean aggregate = aggregates.contains(type);
                final TypeRef repository = persistedBy.get(type);
                if (repository != null) {
                    evidence.add(new Evidence(EvidenceKind.SIGNATURE, "stored by", simpleName(repository)));
                }
                result.put(type, RoleCandidate.of(type, List.of(aggregate ? Role.AGGREGATE_ROOT : Role.ENTITY),
                    null, evidence));
            } else if (marker.isPresent() && marker.get().role() != Role.AGGREGATE_ROOT
                && marker.get().role() != Role.ENTITY) {
                evidence.add(kindEvidence(info));
                result.put(type, RoleCandidate.of(type, List.of(marker.get().role()), null, evidence));
            } else if (withAggregates && identities.contains(type)) {
                evidence.add(kindEvidence(info));
                evidence.add(Evidence.of(EvidenceKind.NAME_SUFFIX, "Id"));
                identityHolder(type).ifPresent(holder -> evidence.add(new Evidence(EvidenceKind.SIGNATURE,
                    "identity field", simpleName(holder))));
                result.put(type, RoleCandidate.of(type, List.of(Role.IDENTITY), null, evidence));
            } else if (withAggregates && aggregates.contains(type)) {
                evidence.add(new Evidence(EvidenceKind.DEPENDENCY, "identity field",
                    identityFields.get(type).name()));
                final TypeRef repository = persistedBy.get(type);
                if (repository != null) {
                    evidence.add(new Evidence(EvidenceKind.SIGNATURE, "loaded and saved",
                        simpleName(repository)));
                }
                result.put(type, RoleCandidate.of(type, List.of(Role.AGGREGATE_ROOT),
                    RoleDetails.none().withIdentityField(identityFields.get(type).name()), evidence));
            } else if (withAggregates && entities.contains(type)) {
                evidence.add(new Evidence(EvidenceKind.DEPENDENCY, "identity field",
                    identityFields.get(type).name()));
                evidence.add(new Evidence(EvidenceKind.DEPENDENCY, "held by an aggregate", ""));
                result.put(type, RoleCandidate.of(type, List.of(Role.ENTITY), null, evidence));
            } else if (repositories.containsKey(type)) {
                result.put(type, repository(type));
            } else if (outboundPorts.contains(type)) {
                continue;
            } else if ((isDataOrClass(info.kind()) || info.kind() == TypeKind.INTERFACE) && isEvent(type)) {
                evidence.add(Evidence.of(EvidenceKind.NAME_SUFFIX, eventSuffix(type)));
                evidence.add(kindEvidence(info));
                result.put(type, RoleCandidate.of(type, List.of(Role.DOMAIN_EVENT), null, evidence));
            } else if (info.kind() == TypeKind.RECORD || valueInterface(info)) {
                evidence.add(kindEvidence(info));
                result.put(type, RoleCandidate.of(type, List.of(Role.VALUE_OBJECT), null, evidence));
            } else if (isClass(info.kind()) && (signatures.stateless(info)
                || simpleName(type).endsWith("Service"))) {
                evidence.add(kindEvidence(info));
                evidence.add(signatures.stateless(info) ? Evidence.of(EvidenceKind.SIGNATURE, "no state")
                    : Evidence.of(EvidenceKind.NAME_SUFFIX, "Service"));
                result.put(type, RoleCandidate.of(type, List.of(Role.DOMAIN_SERVICE), null, evidence));
            }
        }
        return result;
    }

    /**
     * Types to ignore in domain and application that have no other candidate: technical types (annotations,
     * exceptions, mappers, types in packages of transfer objects, errors, utilities and mappers), types nested in
     * services and handlers, and helpers in a service package that are no services themselves.
     *
     * @param candidates the candidates so far
     * @return the further candidates by type, without roles
     */
    public Map<TypeRef, RoleCandidate> ignoredCandidates(final Map<TypeRef, RoleCandidate> candidates) {
        final Map<TypeRef, RoleCandidate> result = new LinkedHashMap<>();
        final Set<TypeRef> services = new TreeSet<>(applicationServices);
        services.addAll(useCaseImplementations);
        final SortedSet<TypeRef> inside = new TreeSet<>(domain);
        inside.addAll(application);
        inside.addAll(technical);
        for (final TypeRef type : inside) {
            final TypeInfo info = facts.info(type);
            if (candidates.containsKey(type) || info.kind() == TypeKind.ENUM) {
                continue;
            }
            final List<Evidence> evidence = new ArrayList<>(List.of(packageEvidence(type)));
            if (technical.contains(type)) {
                evidence.add(technicalEvidence(type, info));
            } else if (type.isNested() && services.contains(enclosing(type))) {
                evidence.add(new Evidence(EvidenceKind.DEPENDENCY, "nested in", simpleName(enclosing(type))));
            } else if (application.contains(type) && PackageSegments.has(packages.get(type), PackageSegments.SERVICE)
                && !services.contains(type)) {
                evidence.add(Evidence.of(EvidenceKind.PACKAGE, "helper in a service package"));
            } else {
                continue;
            }
            result.put(type, RoleCandidate.of(type, List.of(), null, evidence));
        }
        return result;
    }

    /**
     * The sign that makes a type technical.
     */
    private Evidence technicalEvidence(final TypeRef type, final TypeInfo info) {
        if (info.kind() == TypeKind.ANNOTATION) {
            return kindEvidence(info);
        }
        if (OwnMarkers.isMarker(facts, hints, type)) {
            return Evidence.of(EvidenceKind.NAME_SUFFIX, "DDD marker");
        }
        if (exception(type)) {
            return Evidence.of(EvidenceKind.SUPERTYPE, "exception");
        }
        final String name = simpleName(type);
        if (name.endsWith("Mapper") || name.endsWith("MapperImpl")) {
            return Evidence.of(EvidenceKind.NAME_SUFFIX, name.endsWith("Mapper") ? "Mapper" : "MapperImpl");
        }
        return Evidence.of(EvidenceKind.PACKAGE, "technical package");
    }

    /**
     * Tells whether a type is an exception.
     *
     * @param type the type
     * @return {@code true} if it extends {@link Throwable}
     */
    public boolean exception(final TypeRef type) {
        return facts.allSupertypes(type).stream().anyMatch(supertype -> supertype.qualifiedName().equals(
            "java.lang.Throwable") || supertype.qualifiedName().equals("java.lang.Exception")
            || supertype.qualifiedName().equals("java.lang.RuntimeException")
            || supertype.qualifiedName().equals("java.lang.Error"));
    }

    private static TypeRef enclosing(final TypeRef nested) {
        final String name = nested.qualifiedName();
        return TypeRef.of(name.substring(0, name.lastIndexOf('$')));
    }

    /**
     * Candidate of a repository.
     *
     * @param type the repository
     * @return the candidate with the managed aggregate
     */
    public RoleCandidate repository(final TypeRef type) {
        final TypeRef aggregate = repositories.get(type);
        final TypeInfo info = facts.info(type);
        final List<Evidence> evidence = new ArrayList<>(List.of(packageEvidence(type), kindEvidence(info)));
        if (SignatureFacts.loadsAndSaves(info, aggregate)) {
            evidence.add(new Evidence(EvidenceKind.SIGNATURE, "loads and saves", simpleName(aggregate)));
        } else {
            evidence.add(Evidence.of(EvidenceKind.NAME_SUFFIX, "Repository"));
            evidence.add(new Evidence(EvidenceKind.SIGNATURE, "takes or returns", simpleName(aggregate)));
        }
        return RoleCandidate.of(type, List.of(Role.REPOSITORY), RoleDetails.none().withAggregate(aggregate),
            evidence);
    }

    /**
     * Candidate of an inbound port.
     *
     * @param type  the port
     * @param roles the roles
     * @return the candidate
     */
    public RoleCandidate inboundPort(final TypeRef type, final List<Role> roles) {
        final TypeInfo info = facts.info(type);
        final List<Evidence> evidence = new ArrayList<>(List.of(packageEvidence(type), kindEvidence(info)));
        if (simpleName(type).endsWith(USE_CASE)) {
            evidence.add(Evidence.of(EvidenceKind.NAME_SUFFIX, USE_CASE));
        }
        if (SignatureFacts.singleMethod(info)) {
            evidence.add(Evidence.of(EvidenceKind.SIGNATURE, "single method"));
        }
        return RoleCandidate.of(type, roles, null, evidence);
    }

    /**
     * Candidate of an outbound port.
     *
     * @param type  the port
     * @param roles the roles
     * @return the candidate
     */
    public RoleCandidate outboundPort(final TypeRef type, final List<Role> roles) {
        final List<Evidence> evidence = new ArrayList<>(List.of(packageEvidence(type),
            kindEvidence(facts.info(type))));
        if (simpleName(type).endsWith("Port")) {
            evidence.add(Evidence.of(EvidenceKind.NAME_SUFFIX, "Port"));
        }
        if (implemented(type)) {
            evidence.add(Evidence.of(EvidenceKind.SUPERTYPE, "implemented by an adapter"));
        }
        return RoleCandidate.of(type, roles, null, evidence);
    }

    /**
     * Tells whether an analysed class implements a port.
     *
     * @param port the port
     * @return {@code true} if a class implements it
     */
    public boolean implemented(final TypeRef port) {
        return signatures.subtypes(port).stream().anyMatch(type -> isClass(kind(type)));
    }

    /**
     * Candidates of the commands: records of the application ending with {@code Command} or {@code Query} that a
     * use case or service takes.
     *
     * @return the candidates by type
     */
    public Map<TypeRef, RoleCandidate> commandCandidates() {
        final Map<TypeRef, RoleCandidate> result = new LinkedHashMap<>();
        commands.forEach((type, query) -> result.put(type, RoleCandidate.of(type, List.of(Role.DOMAIN_COMMAND),
            query ? new RoleDetails(null, null, null, null, null, true, null, null, null, null) : null,
            List.of(packageEvidence(type), Evidence.of(EvidenceKind.NAME_SUFFIX, query ? "Query" : "Command"),
                Evidence.of(EvidenceKind.SIGNATURE, "parameter of a use case")))));
        return result;
    }

    /**
     * Candidates of the application services: classes of the application that use ports, end with
     * {@code Service} or lie in a service package.
     *
     * @return the candidates by type
     */
    public Map<TypeRef, RoleCandidate> serviceCandidates() {
        final Set<TypeRef> ports = new TreeSet<>(outboundPorts);
        ports.addAll(repositories.keySet());
        final Map<TypeRef, RoleCandidate> result = new LinkedHashMap<>();
        for (final TypeRef type : applicationServices) {
            final List<Evidence> evidence = new ArrayList<>(List.of(packageEvidence(type),
                kindEvidence(facts.info(type))));
            if (simpleName(type).endsWith("Service")) {
                evidence.add(Evidence.of(EvidenceKind.NAME_SUFFIX, "Service"));
            }
            if (SignatureFacts.hasFieldOf(facts.info(type), ports)) {
                evidence.add(Evidence.of(EvidenceKind.DEPENDENCY, "uses outbound ports"));
            }
            result.put(type, RoleCandidate.of(type, List.of(Role.APPLICATION_SERVICE), null, evidence));
        }
        return result;
    }

    /**
     * Candidate of a class that implements an inbound port.
     *
     * @param type the class
     * @return the candidate
     */
    public RoleCandidate useCaseImplementation(final TypeRef type) {
        final List<Evidence> evidence = new ArrayList<>(List.of(packageEvidence(type),
            Evidence.of(EvidenceKind.SUPERTYPE, "implements a use case")));
        suffixOf(type, List.of("Handler", "Service", "Interactor")).ifPresent(suffix ->
            evidence.add(Evidence.of(EvidenceKind.NAME_SUFFIX, suffix)));
        return RoleCandidate.of(type, List.of(Role.APPLICATION_SERVICE), null, evidence);
    }

    /**
     * Tells whether a data type of the application is a read model: returned by a reading outbound port (its name
     * says {@code Query}, {@code Read}, {@code Finder}, {@code Lookup} or {@code Search}) or named after a
     * projection.
     *
     * @param type the type
     * @return the sign, empty if it is no read model
     */
    public Optional<Evidence> readModelEvidence(final TypeRef type) {
        final Optional<String> suffix = suffixOf(type, READ_MODEL_SUFFIXES);
        if (suffix.isPresent()) {
            return Optional.of(Evidence.of(EvidenceKind.NAME_SUFFIX, suffix.get()));
        }
        return outboundPorts.stream().filter(HexagonalCandidates::reading).filter(port -> facts.info(port).methods()
            .stream().anyMatch(method -> SignatureFacts.returns(method, type))).findFirst()
            .map(port -> new Evidence(EvidenceKind.SIGNATURE, "returned by a reading port", simpleName(port)));
    }

    private static boolean reading(final TypeRef port) {
        final String name = simpleName(port);
        return READING_PORT_WORDS.stream().anyMatch(name::contains);
    }

    /**
     * Tells whether a type lies in a package of data types of the application, e.g. {@code application.model}.
     *
     * @param type the type
     * @return {@code true} in such a package
     */
    public boolean inModel(final TypeRef type) {
        return application.contains(type) && PackageSegments.has(packages.get(type), PackageSegments.MODEL);
    }

    /**
     * Tells whether a type is a helper: a builder or a holder of constants or static functions.
     *
     * @param type the type
     * @return the ending that marks it, empty for none
     */
    public Optional<String> helperSuffix(final TypeRef type) {
        return suffixOf(type, HELPER_SUFFIXES);
    }

    /**
     * Sign of the package of a type, e.g. {@code application.port.in..}.
     *
     * @param type the type
     * @return the sign
     */
    public Evidence packageEvidence(final TypeRef type) {
        final String relative = packages.getOrDefault(type, facts.relativePackage(type));
        return Evidence.of(EvidenceKind.PACKAGE, relative.isEmpty() ? "(base package)" : relative + "..");
    }

    /**
     * Sign of the kind of a type, e.g. {@code record}.
     *
     * @param info the type
     * @return the sign
     */
    public static Evidence kindEvidence(final TypeInfo info) {
        return Evidence.of(EvidenceKind.TYPE_KIND, info.kind().name().toLowerCase(Locale.ROOT).replace('_', ' '));
    }

    /**
     * Adapter section: packages of primary and secondary adapters and of the outbound ports, and the package of the
     * types the inbound adapters exchange.
     *
     * @return the section
     */
    public AdapterStructure adapterStructure() {
        final String in = PackageSegments.commonPattern(primaryAdapters.stream().map(packages::get).toList(),
            PackageSegments.INBOUND);
        final String out = PackageSegments.commonPattern(secondaryAdapters.stream().map(packages::get).toList(),
            PackageSegments.OUTBOUND);
        final Set<TypeRef> ports = new TreeSet<>(outboundPorts);
        ports.addAll(repositories.keySet());
        final String portPackage = out == null ? null : PackageSegments.commonPattern(ports.stream()
            .map(packages::get).toList(), PackageSegments.OUTBOUND);
        return new AdapterStructure(apiModelPackage(), in, out, portPackage, null);
    }

    /**
     * Package of the types in the signatures of the interfaces the inbound adapters implement, if it lies outside
     * the adapters, e.g. {@code api.rest.model}.
     */
    private String apiModelPackage() {
        final SortedSet<String> used = new TreeSet<>();
        for (final TypeRef adapter : primaryAdapters) {
            for (final TypeRef api : facts.allSupertypes(adapter)) {
                final TypeInfo info = facts.info(api);
                if (info == null || !facts.inBase(api) || adapters.contains(api)) {
                    continue;
                }
                info.methods().forEach(method -> {
                    method.parameterTypes().forEach(type -> addModelPackage(used, type));
                    addModelPackage(used, method.returnType());
                });
            }
        }
        if (used.isEmpty()) {
            return null;
        }
        final String pattern = PackageSegments.commonPattern(used, Set.of());
        return pattern == null ? null : pattern.substring(0, pattern.length() - 2);
    }

    private void addModelPackage(final Set<String> used, final TypeRef type) {
        if (facts.info(type) != null && facts.inBase(type) && !adapters.contains(type)
            && PackageSegments.area(facts.relativePackage(type)) == Area.OTHER) {
            used.add(facts.relativePackage(type));
        }
    }

    private Optional<TypeRef> identityHolder(final TypeRef identity) {
        return identityFields.entrySet().stream().filter(entry -> entry.getValue().type().equals(identity))
            .map(Map.Entry::getKey).findFirst();
    }

    private boolean valueInterface(final TypeInfo info) {
        if (info.kind() != TypeKind.INTERFACE) {
            return false;
        }
        final SortedSet<TypeRef> implementations = signatures.subtypes(info.type());
        return !implementations.isEmpty() && implementations.stream().allMatch(type -> {
            final TypeKind kind = kind(type);
            return kind == TypeKind.RECORD || kind == TypeKind.INTERFACE || kind == TypeKind.ENUM;
        });
    }

    private boolean isEvent(final TypeRef type) {
        return !eventSuffix(type).isEmpty();
    }

    /**
     * Ending that marks an event: {@code Event} or a past participle such as {@code Placed}.
     */
    private String eventSuffix(final TypeRef type) {
        final String name = simpleName(type);
        if (name.endsWith("Event")) {
            return "Event";
        }
        final String[] words = name.split("(?=[A-Z])");
        final String last = words[words.length - 1];
        return words.length > 1 && last.length() > 3 && last.endsWith("ed") ? last : "";
    }

    private Optional<String> suffixOf(final TypeRef type, final List<String> suffixes) {
        return suffixes.stream().filter(simpleName(type)::endsWith).findFirst();
    }

    private TypeKind kind(final TypeRef type) {
        final TypeInfo info = facts.info(type);
        return info == null ? null : info.kind();
    }

    private static boolean isClass(final TypeKind kind) {
        return kind == TypeKind.CLASS || kind == TypeKind.ABSTRACT_CLASS;
    }

    private static boolean isDataOrClass(final TypeKind kind) {
        return kind == TypeKind.RECORD || isClass(kind);
    }

    private static String simpleName(final TypeRef type) {
        return SignatureFacts.simpleName(type);
    }

    /**
     * Keeps the candidates of types that match a condition.
     *
     * @param candidates the candidates by type
     * @param condition  the condition on the type
     * @return the kept candidates
     */
    public static Map<TypeRef, RoleCandidate> filter(final Map<TypeRef, RoleCandidate> candidates,
            final Predicate<TypeRef> condition) {
        final Map<TypeRef, RoleCandidate> result = new LinkedHashMap<>();
        candidates.forEach((type, candidate) -> {
            if (condition.test(type)) {
                result.put(type, candidate);
            }
        });
        return result;
    }
}
