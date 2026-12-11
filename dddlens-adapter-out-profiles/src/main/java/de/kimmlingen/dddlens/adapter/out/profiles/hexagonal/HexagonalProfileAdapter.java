package de.kimmlingen.dddlens.adapter.out.profiles.hexagonal;

import de.kimmlingen.dddlens.adapter.out.profiles.HexagonalCandidates;
import de.kimmlingen.dddlens.adapter.out.profiles.ProfileSupport;
import de.kimmlingen.dddlens.application.analysis.port.out.ArchitectureProfilePort;
import de.kimmlingen.dddlens.domain.analysis.Evidence;
import de.kimmlingen.dddlens.domain.analysis.EvidenceKind;
import de.kimmlingen.dddlens.domain.analysis.ProfileAssessment;
import de.kimmlingen.dddlens.domain.analysis.ProfileCharacteristic;
import de.kimmlingen.dddlens.domain.analysis.ProfileProposal;
import de.kimmlingen.dddlens.domain.analysis.RoleCandidate;
import de.kimmlingen.dddlens.domain.analysis.StructureProposal;
import de.kimmlingen.dddlens.domain.analysis.TypeFacts;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

/**
 * Profile of a hexagonal application with a framework-free domain: aggregates with identities, values, events and
 * domain services in the domain; use cases, commands, services, read models and ports in the application. The scope
 * covers domain and application; the adapters stay outside and get their roles by inheritance from the ports.
 */
public class HexagonalProfileAdapter implements ArchitectureProfilePort {

    private final TechnologyHints hints;

    /**
     * Creates the profile without hints of technologies.
     */
    public HexagonalProfileAdapter() {
        this(TechnologyHints.NONE);
    }

    /**
     * Creates the profile with what the technologies of the run name.
     *
     * @param hints what the technologies name
     */
    public HexagonalProfileAdapter(final TechnologyHints hints) {
        this.hints = hints == null ? TechnologyHints.NONE : hints;
    }

    /** Name of the profile. */
    public static final String NAME = "hexagonal";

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
        final HexagonalCandidates building = new HexagonalCandidates(facts, hints);
        final Map<TypeRef, RoleCandidate> candidates = candidates(building);
        final List<String> scope = scope(building);
        final boolean domain = !building.domain().isEmpty();
        final boolean frameworkFree = domain && building.frameworkFreeDomain();
        final int ports = building.inboundPorts().size() + building.outboundPorts().size()
            + building.repositories().size();
        return new ProfileAssessment(NAME, ProfileSupport.coverage(facts, scope, candidates,
            building.useCaseImplementations()), List.of(
                ProfileCharacteristic.excluding("framework-free domain", frameworkFree, domain
                    ? building.domain().size() + " types in " + String.join(", ", building.roots(building.domain()))
                        + (frameworkFree ? " without framework references" : " with framework references")
                    : "no domain package"),
                ProfileCharacteristic.excluding("aggregate", !building.aggregates().isEmpty(),
                    building.aggregates().size() + " domain types with an identity held by no other"),
                new ProfileCharacteristic("ports", true, ports > 0, ports + " port interfaces outside the adapters")));
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ProfileProposal propose(final TypeFacts facts) {
        final HexagonalCandidates building = new HexagonalCandidates(facts, hints);
        final Map<TypeRef, RoleCandidate> candidates = candidates(building);
        return new ProfileProposal(ProfileSupport.withoutCodeRoles(facts, candidates), new StructureProposal(
            scope(building), List.of(), !building.useCaseImplementations().isEmpty(), building.adapterStructure()));
    }

    private static List<String> scope(final HexagonalCandidates building) {
        final TreeSet<TypeRef> inside = new TreeSet<>(building.domain());
        inside.addAll(building.application());
        return building.roots(inside);
    }

    private static Map<TypeRef, RoleCandidate> candidates(final HexagonalCandidates building) {
        final Map<TypeRef, RoleCandidate> result = new LinkedHashMap<>(building.domainCandidates(true));
        building.repositories().keySet().forEach(type -> result.putIfAbsent(type, building.repository(type)));
        building.inboundPorts().forEach(type -> result.put(type, building.inboundPort(type,
            List.of(Role.APPLICATION_SERVICE))));
        // With use case interfaces the outbound ports are services the use cases call; without them they are
        // ports in the sense of the hexagonal architecture only.
        final Role outbound = building.inboundPorts().isEmpty() ? Role.SECONDARY_PORT : Role.OUTBOUND_SERVICE;
        building.outboundPorts().forEach(type -> result.put(type, building.outboundPort(type, List.of(outbound))));
        result.putAll(building.commandCandidates());
        building.serviceCandidates().forEach(result::putIfAbsent);
        building.ignoredCandidates(result).forEach(result::putIfAbsent);
        for (final TypeRef type : building.application()) {
            if (result.containsKey(type) || building.useCaseImplementations().contains(type)) {
                continue;
            }
            dataType(building, type).ifPresent(candidate -> result.put(type, candidate));
        }
        return result;
    }

    /**
     * Data types of the application: read models when an outbound port returns them or their name says so, other
     * records and the types of a model package as application models.
     */
    private static Optional<RoleCandidate> dataType(final HexagonalCandidates building, final TypeRef type) {
        final TypeInfo info = building.facts().info(type);
        if (info.kind() == TypeKind.ENUM || info.kind() == TypeKind.ANNOTATION
            || info.kind() == TypeKind.INTERFACE && !building.inModel(type)) {
            return Optional.empty();
        }
        final List<Evidence> evidence = new ArrayList<>(List.of(building.packageEvidence(type),
            HexagonalCandidates.kindEvidence(info)));
        final Optional<Evidence> readModel = building.readModelEvidence(type);
        if (readModel.isPresent()) {
            evidence.add(readModel.get());
            return Optional.of(RoleCandidate.of(type, List.of(Role.READ_MODEL), null, evidence));
        }
        if (info.kind() == TypeKind.RECORD || building.inModel(type)) {
            if (info.kind() != TypeKind.RECORD) {
                evidence.add(Evidence.of(EvidenceKind.PACKAGE, "model package"));
            }
            return Optional.of(RoleCandidate.of(type, List.of(Role.APPLICATION_MODEL), null, evidence));
        }
        return Optional.empty();
    }
}
