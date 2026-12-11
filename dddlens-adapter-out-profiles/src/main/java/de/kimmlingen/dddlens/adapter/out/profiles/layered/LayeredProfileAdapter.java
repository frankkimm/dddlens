package de.kimmlingen.dddlens.adapter.out.profiles.layered;

import de.kimmlingen.dddlens.adapter.out.profiles.HexagonalCandidates;
import de.kimmlingen.dddlens.adapter.out.profiles.OwnMarkers;
import de.kimmlingen.dddlens.adapter.out.profiles.PackageSegments;
import de.kimmlingen.dddlens.adapter.out.profiles.ProfileSupport;
import de.kimmlingen.dddlens.adapter.out.profiles.SignatureFacts;
import de.kimmlingen.dddlens.application.analysis.port.out.ArchitectureProfilePort;
import de.kimmlingen.dddlens.domain.analysis.AdapterStructure;
import de.kimmlingen.dddlens.domain.analysis.Evidence;
import de.kimmlingen.dddlens.domain.analysis.EvidenceKind;
import de.kimmlingen.dddlens.domain.analysis.ProfileAssessment;
import de.kimmlingen.dddlens.domain.analysis.ProfileCharacteristic;
import de.kimmlingen.dddlens.domain.analysis.ProfileProposal;
import de.kimmlingen.dddlens.domain.analysis.RoleCandidate;
import de.kimmlingen.dddlens.domain.analysis.StructureProposal;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Profile of an application in layers whose persistence entities serve as domain model: entities that a repository
 * of their own stores are aggregates, also when another entity holds them; other owned ones are entities; embeddables
 * are identities or values; repositories, services and controllers complete the picture. Annotations are recognised
 * by name only, for Jakarta and Java persistence alike.
 */
public class LayeredProfileAdapter implements ArchitectureProfilePort {

    private final TechnologyHints hints;

    /**
     * Creates the profile without hints of technologies.
     */
    public LayeredProfileAdapter() {
        this(TechnologyHints.NONE);
    }

    /**
     * Creates the profile with what the technologies of the run name.
     *
     * @param hints what the technologies name
     */
    public LayeredProfileAdapter(final TechnologyHints hints) {
        this.hints = hints == null ? TechnologyHints.NONE : hints;
    }

    /** Name of the profile. */
    public static final String NAME = "layered";


    private static final List<String> OWNING = List.of("OneToMany", "OneToOne", "ManyToMany");


    private static final List<String> TRANSFER_SUFFIXES = List.of("Dto", "DTO", "Request", "Response");

    /**
     * {@inheritDoc}.
     */
    @Override
    public String name() {
        return NAME;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ProfileAssessment assess(final TypeFacts facts) {
        final Recognition recognition = new Recognition(facts, hints);
        final Map<TypeRef, RoleCandidate> candidates = recognition.candidates();
        final boolean ownDomain = new HexagonalCandidates(facts, hints).frameworkFreeDomain()
            && !new HexagonalCandidates(facts, hints).domain().isEmpty();
        return new ProfileAssessment(NAME, ProfileSupport.coverage(facts, scope(facts, candidates), candidates,
            List.of()), List.of(
                ProfileCharacteristic.excluding("persistence entities", !recognition.entities.isEmpty(),
                    recognition.entities.size() + " types with a persistence annotation"),
                ProfileCharacteristic.excluding("no own domain layer", !ownDomain, ownDomain
                    ? "a framework-free domain package exists" : "the entities serve as domain model"),
                new ProfileCharacteristic("repositories", true, !recognition.repositories.isEmpty(),
                    recognition.repositories.size() + " repositories")));
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ProfileProposal propose(final TypeFacts facts) {
        final Recognition recognition = new Recognition(facts, hints);
        final Map<TypeRef, RoleCandidate> candidates = recognition.candidates();
        final String in = PackageSegments.commonPattern(recognition.controllers.stream()
            .map(facts::relativePackage).toList(), PackageSegments.INBOUND);
        return new ProfileProposal(ProfileSupport.withoutCodeRoles(facts, candidates), new StructureProposal(
            scope(facts, candidates), List.of(), false, new AdapterStructure(null, in, null, null, null)));
    }

    /**
     * The areas of all types with a candidate.
     */
    private static List<String> scope(final TypeFacts facts, final Map<TypeRef, RoleCandidate> candidates) {
        // Controllers get their role from the adapter section; their packages also hold forms, converters and
        // other helpers of the web layer that need no role, so they stay out of the scope.
        return candidates.values().stream().filter(candidate -> facts.inBase(candidate.type()))
            .filter(candidate -> !candidate.roles().isEmpty()
                && !candidate.roles().equals(List.of(Role.PRIMARY_ADAPTER)))
            .map(candidate -> facts.relativePackage(candidate.type()))
            .map(PackageSegments::root).filter(root -> !root.isEmpty()).distinct().sorted().toList();
    }

    /** Recognition of the building blocks of one application. */
    private static final class Recognition {

        private final TypeFacts facts;
        private final SignatureFacts signatures;
        private final SortedSet<TypeRef> entities = new TreeSet<>();
        private final SortedSet<TypeRef> owned = new TreeSet<>();
        private final SortedSet<TypeRef> embeddables = new TreeSet<>();
        private final SortedSet<TypeRef> embeddedIds = new TreeSet<>();
        private final SortedMap<TypeRef, TypeRef> repositories = new TreeMap<>();
        private final SortedSet<TypeRef> controllers = new TreeSet<>();

        private final TechnologyHints hints;

        Recognition(final TypeFacts facts, final TechnologyHints hints) {
            this.hints = hints;
            this.facts = facts;
            this.signatures = new SignatureFacts(facts, hints);
            for (final TypeInfo info : facts.types().values()) {
                if (!facts.inBase(info.type())) {
                    continue;
                }
                if (persistence(info, "Entity")) {
                    entities.add(info.type());
                } else if (persistence(info, "Embeddable")) {
                    embeddables.add(info.type());
                }
            }
            // An entity owned by another entity or by an embeddable, e.g. the legs of an embedded itinerary.
            for (final TypeRef holder : holders()) {
                for (final FieldInfo field : facts.info(holder).fields()) {
                    if (owning(field) && entities.contains(field.type())) {
                        owned.add(field.type());
                    }
                }
            }
            for (final TypeRef entity : entities) {
                // The key may be declared once in a common superclass of the entities.
                final List<TypeRef> owners = new ArrayList<>(List.of(entity));
                owners.addAll(facts.allSupertypes(entity));
                owners.stream().map(facts::info).filter(Objects::nonNull).flatMap(info -> info.fields().stream())
                    .filter(field -> annotated(field, "EmbeddedId")).forEach(field -> embeddedIds.add(field.type()));
            }
            for (final TypeInfo info : facts.types().values()) {
                if (info.kind() == TypeKind.ENUM || info.kind() == TypeKind.ANNOTATION || !facts.inBase(info.type())
                    || !SignatureFacts.simpleName(info.type()).endsWith("Repository")
                    && facts.allSupertypes(info.type()).stream().noneMatch(supertype -> SignatureFacts.simpleName(
                        supertype).endsWith("Repository"))) {
                    continue;
                }
                managed(info).ifPresent(entity -> repositories.put(info.type(), entity));
            }
            facts.types().values().stream().filter(info -> facts.inBase(info.type()) && isClass(info.kind())
                && signatures.inboundAnnotated(info))
                .map(TypeInfo::type).forEach(controllers::add);
        }

        Map<TypeRef, RoleCandidate> candidates() {
            final Map<TypeRef, RoleCandidate> result = new LinkedHashMap<>();
            for (final TypeRef entity : entities) {
                final Evidence annotation = Evidence.of(EvidenceKind.ANNOTATION, "Entity");
                // a repository of its own stores and loads it alone: an aggregate, even if another entity holds it
                if (repositories.containsValue(entity)) {
                    final String identity = identity(entity).orElse(null);
                    result.put(entity, RoleCandidate.of(entity, List.of(Role.AGGREGATE_ROOT),
                        RoleDetails.none().withIdentityField(identity), List.of(annotation,
                            new Evidence(EvidenceKind.SIGNATURE, "stored by", repositoryOf(entity)))));
                } else if (owned.contains(entity)) {
                    result.put(entity, RoleCandidate.of(entity, List.of(Role.ENTITY), identityDetails(entity),
                        List.of(annotation, new Evidence(EvidenceKind.DEPENDENCY, "owned", owner(entity)))));
                } else {
                    result.put(entity, RoleCandidate.of(entity, List.of(Role.ENTITY), identityDetails(entity),
                        List.of(annotation)));
                }
            }
            for (final TypeRef embeddable : embeddables) {
                final Evidence annotation = Evidence.of(EvidenceKind.ANNOTATION, "Embeddable");
                final List<Evidence> evidence = new ArrayList<>(List.of(annotation));
                OwnMarkers.of(facts, hints, embeddable).ifPresent(marker -> evidence.add(marker.evidence()));
                if (embeddedIds.contains(embeddable)) {
                    evidence.add(Evidence.of(EvidenceKind.SIGNATURE, "embedded id"));
                }
                // An entity or another embeddable holding it as a field shows that it is part of the model.
                entities.stream().filter(owner -> embeds(owner, embeddable)).findFirst()
                    .or(() -> embeddables.stream().filter(owner -> embeds(owner, embeddable)).findFirst())
                    .ifPresent(owner -> evidence.add(new Evidence(EvidenceKind.SIGNATURE, "embedded in",
                        owner.simpleName())));
                result.put(embeddable, RoleCandidate.of(embeddable, List.of(embeddedIds.contains(embeddable)
                    ? Role.IDENTITY : Role.VALUE_OBJECT), null, evidence));
            }
            for (final TypeRef entity : entities) {
                final Optional<OwnMarkers.Marker> marker = OwnMarkers.of(facts, hints, entity);
                final RoleCandidate candidate = result.get(entity);
                if (marker.isPresent() && candidate != null) {
                    final List<Evidence> evidence = new ArrayList<>(candidate.evidence());
                    evidence.add(marker.get().evidence());
                    result.put(entity, RoleCandidate.of(entity, candidate.roles(), candidate.details(), evidence));
                }
            }
            repositories.forEach((repository, entity) -> result.put(repository, RoleCandidate.of(repository,
                List.of(Role.REPOSITORY), RoleDetails.none().withAggregate(entity), List.of(
                    Evidence.of(EvidenceKind.NAME_SUFFIX, "Repository"), new Evidence(EvidenceKind.SIGNATURE,
                        "stores", entity.simpleName())))));
            for (final TypeInfo info : facts.types().values()) {
                final TypeRef type = info.type();
                if (result.containsKey(type) || !facts.inBase(type)) {
                    continue;
                }
                final Optional<OwnMarkers.Marker> marker = OwnMarkers.of(facts, hints, type);
                if (facts.allSupertypes(type).stream().anyMatch(supertype -> supertype.qualifiedName()
                    .equals("java.lang.Throwable"))) {
                    result.put(type, RoleCandidate.of(type, List.of(), null, List.of(Evidence.of(
                        EvidenceKind.SUPERTYPE, "exception"), HexagonalCandidates.kindEvidence(info))));
                } else if (OwnMarkers.isMarker(facts, hints, type)) {
                    result.put(type, RoleCandidate.of(type, List.of(), null, List.of(Evidence.of(
                        EvidenceKind.NAME_SUFFIX, "DDD marker"), HexagonalCandidates.kindEvidence(info))));
                } else if (marker.isPresent() && info.kind() != TypeKind.ENUM) {
                    result.put(type, RoleCandidate.of(type, List.of(marker.get().role()), null, List.of(
                        marker.get().evidence(), HexagonalCandidates.kindEvidence(info))));
                } else if (controllers.contains(type)) {
                    result.put(type, RoleCandidate.of(type, List.of(Role.PRIMARY_ADAPTER), null, List.of(
                        Evidence.of(EvidenceKind.ANNOTATION, "inbound interface"),
                        HexagonalCandidates.kindEvidence(info))));
                } else if (created(info).isPresent()) {
                    // A factory of the model creates its entities and is a domain service.
                    result.put(type, RoleCandidate.of(type, List.of(Role.DOMAIN_SERVICE), null, List.of(
                        Evidence.of(EvidenceKind.NAME_SUFFIX, "Factory"), new Evidence(EvidenceKind.SIGNATURE,
                            "creates", created(info).get().simpleName()), HexagonalCandidates.kindEvidence(info))));
                } else if (service(info)) {
                    result.put(type, RoleCandidate.of(type, List.of(Role.APPLICATION_SERVICE), null, List.of(
                        Evidence.of(EvidenceKind.DEPENDENCY, "uses repositories"),
                        HexagonalCandidates.kindEvidence(info))));
                } else if (TRANSFER_SUFFIXES.stream().anyMatch(SignatureFacts.simpleName(type)::endsWith)
                    && info.kind() != TypeKind.INTERFACE) {
                    result.put(type, RoleCandidate.of(type, List.of(), null, List.of(Evidence.of(
                        EvidenceKind.NAME_SUFFIX, TRANSFER_SUFFIXES.stream().filter(SignatureFacts.simpleName(type)
                            ::endsWith).findFirst().orElseThrow()), HexagonalCandidates.kindEvidence(info))));
                }
            }
            serviceInterfaces(result);
            return result;
        }

        /**
         * Gives the interfaces of the application services the role as well: callers use the interface, so it
         * names the use cases, e.g. {@code BookingService} implemented by {@code BookingServiceImpl}.
         */
        private void serviceInterfaces(final Map<TypeRef, RoleCandidate> result) {
            final List<RoleCandidate> services = result.values().stream()
                .filter(candidate -> candidate.roles().contains(Role.APPLICATION_SERVICE)).toList();
            for (final RoleCandidate service : services) {
                for (final TypeRef supertype : facts.info(service.type()).supertypes()) {
                    final TypeInfo info = facts.info(supertype);
                    if (info != null && facts.inBase(supertype) && info.kind() == TypeKind.INTERFACE
                        && SignatureFacts.simpleName(supertype).endsWith("Service")
                        && (!result.containsKey(supertype) || result.get(supertype).roles().isEmpty())) {
                        result.put(supertype, RoleCandidate.of(supertype, List.of(Role.APPLICATION_SERVICE), null,
                            List.of(new Evidence(EvidenceKind.SIGNATURE, "implemented by",
                                service.type().simpleName()), HexagonalCandidates.kindEvidence(info))));
                    }
                }
            }
        }

        private boolean service(final TypeInfo info) {
            // The name may also be that of an implementation, e.g. BookingServiceImpl, or come from its interface.
            final boolean named = SignatureFacts.simpleName(info.type()).matches(".*Service(Impl)?")
                || info.supertypes().stream().anyMatch(supertype -> facts.inBase(supertype)
                    && SignatureFacts.simpleName(supertype).endsWith("Service"));
            return isClass(info.kind()) && SignatureFacts.hasFieldOf(info, repositories.keySet())
                && (named || info.annotations().stream()
                    .anyMatch(annotation -> hints.serviceAnnotations().contains(annotation.qualifiedName())));
        }

        /**
         * The entity a repository stores: the first entity among the type arguments of its supertypes, otherwise
         * the first entity its methods take or return.
         */
        private Optional<TypeRef> managed(final TypeInfo repository) {
            final Optional<TypeRef> argument = repository.supertypeArguments().values().stream()
                .flatMap(List::stream).filter(entities::contains).findFirst();
            if (argument.isPresent()) {
                return argument;
            }
            return entities.stream().filter(entity -> repository.methods().stream().anyMatch(method ->
                SignatureFacts.takes(method, entity) || SignatureFacts.returns(method, entity))).findFirst();
        }

        private RoleDetails identityDetails(final TypeRef entity) {
            return RoleDetails.none().withIdentityField(identity(entity).orElse(null));
        }

        /**
         * The identity field of an entity, also one declared in a superclass such as a common base entity.
         */
        private Optional<String> identity(final TypeRef entity) {
            final List<TypeRef> owners = new ArrayList<>(List.of(entity));
            owners.addAll(facts.allSupertypes(entity));
            return owners.stream().map(facts::info).filter(Objects::nonNull)
                .flatMap(info -> info.fields().stream()).filter(field -> annotated(field, "Id")
                    || annotated(field, "EmbeddedId")).map(FieldInfo::name).findFirst();
        }

        /**
         * The entities and embeddables, which may hold owned entities.
         */
        private List<TypeRef> holders() {
            final List<TypeRef> holders = new ArrayList<>(entities);
            holders.addAll(embeddables);
            return holders;
        }

        private String owner(final TypeRef entity) {
            return holders().stream().filter(candidate -> facts.info(candidate).fields().stream()
                .anyMatch(field -> owning(field) && field.type().equals(entity))).map(TypeRef::simpleName)
                .findFirst().orElse("");
        }

        private String repositoryOf(final TypeRef entity) {
            return repositories.entrySet().stream().filter(entry -> entry.getValue().equals(entity))
                .map(entry -> entry.getKey().simpleName()).findFirst().orElse("");
        }

        private boolean persistence(final TypeInfo info, final String annotation) {
            return hints.persistencePackages().stream().anyMatch(prefix -> info.annotations().contains(TypeRef.of(prefix
                + annotation)));
        }

        private boolean annotated(final FieldInfo field, final String annotation) {
            return hints.persistencePackages().stream().anyMatch(prefix -> field.annotated(prefix + annotation));
        }

        /**
         * The entity a factory creates: a class named after a factory with a public method returning an entity.
         */
        private Optional<TypeRef> created(final TypeInfo info) {
            if (!isClass(info.kind()) || !SignatureFacts.simpleName(info.type()).endsWith("Factory")) {
                return Optional.empty();
            }
            return info.methods().stream().filter(MethodInfo::publicMethod).map(MethodInfo::returnType)
                .filter(entities::contains).findFirst();
        }

        /**
         * Tells whether a type holds an embeddable as a field.
         */
        private boolean embeds(final TypeRef owner, final TypeRef embeddable) {
            return !owner.equals(embeddable) && facts.info(owner).fields().stream()
                .anyMatch(field -> field.type().equals(embeddable));
        }

        /**
         * A relation that owns its target: it cascades all or removal, or removes orphans.
         */
        private boolean owning(final FieldInfo field) {
            for (final String prefix : hints.persistencePackages()) {
                for (final String relation : OWNING) {
                    final SortedMap<String, String> attributes = field.annotations().get(TypeRef.of(prefix
                        + relation));
                    if (attributes != null && (List.of(attributes.getOrDefault("cascade", "").split(","))
                        .stream().anyMatch(cascade -> cascade.equals("ALL") || cascade.equals("REMOVE"))
                        || "true".equals(attributes.get("orphanRemoval")))) {
                        return true;
                    }
                }
            }
            return false;
        }

        private static boolean isClass(final TypeKind kind) {
            return kind == TypeKind.CLASS || kind == TypeKind.ABSTRACT_CLASS;
        }
    }
}
