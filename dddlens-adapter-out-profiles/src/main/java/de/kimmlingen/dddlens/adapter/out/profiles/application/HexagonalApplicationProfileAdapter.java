package de.kimmlingen.dddlens.adapter.out.profiles.application;

import de.kimmlingen.dddlens.adapter.out.profiles.HexagonalCandidates;
import de.kimmlingen.dddlens.adapter.out.profiles.ProfileSupport;
import de.kimmlingen.dddlens.adapter.out.profiles.SignatureFacts;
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
import java.util.TreeSet;

/**
 * Profile of a hexagonal application without domain model, e.g. a service that imports, passes on or combines
 * data: use cases, commands and ports in the application, a model package of data types, and the adapters. The scope
 * covers application and adapters, and a domain package of values if there is one. The model package is treated as a
 * whole: all its types are application models, except identities, commands and helpers.
 */
public class HexagonalApplicationProfileAdapter implements ArchitectureProfilePort {

    private final TechnologyHints hints;

    /**
     * Creates the profile without hints of technologies.
     */
    public HexagonalApplicationProfileAdapter() {
        this(TechnologyHints.NONE);
    }

    /**
     * Creates the profile with what the technologies of the run name.
     *
     * @param hints what the technologies name
     */
    public HexagonalApplicationProfileAdapter(final TechnologyHints hints) {
        this.hints = hints == null ? TechnologyHints.NONE : hints;
    }

    /** Name of the profile. */
    public static final String NAME = "hexagonal-application";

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
        // the inbound adapters outside the adapter packages do not count, so that they never change the choice
        final Map<TypeRef, RoleCandidate> candidates = candidates(building, false);
        final boolean ports = !building.inboundPorts().isEmpty()
            && building.outboundPorts().size() + building.repositories().size() > 0;
        return new ProfileAssessment(NAME, ProfileSupport.coverage(facts, scope(building, false), candidates,
            List.of()),
            List.of(
                new ProfileCharacteristic("ports in both directions", true, ports, building.inboundPorts().size()
                    + " inbound and " + (building.outboundPorts().size() + building.repositories().size())
                    + " outbound ports"),
                new ProfileCharacteristic("adapters", true, !building.adapters().isEmpty(),
                    building.adapters().size() + " types in the adapter packages"),
                ProfileCharacteristic.excluding("no aggregate", building.aggregates().isEmpty(),
                    building.aggregates().size() + " domain types with an identity held by no other")));
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ProfileProposal propose(final TypeFacts facts) {
        final HexagonalCandidates building = new HexagonalCandidates(facts, hints);
        return new ProfileProposal(ProfileSupport.withoutCodeRoles(facts, candidates(building, true)),
            new StructureProposal(scope(building, true), List.of(), false, building.adapterStructure()));
    }

    private static List<String> scope(final HexagonalCandidates building, final boolean outside) {
        final TreeSet<TypeRef> inside = new TreeSet<>(building.domain());
        inside.addAll(building.application());
        inside.addAll(building.adapters());
        if (outside) {
            inside.addAll(building.primaryAdaptersOutside());
        }
        return building.roots(inside);
    }

    private static Map<TypeRef, RoleCandidate> candidates(final HexagonalCandidates building,
            final boolean outside) {
        final Map<TypeRef, RoleCandidate> result = new LinkedHashMap<>(building.domainCandidates(false));
        building.inboundPorts().forEach(type -> result.put(type, building.inboundPort(type,
            List.of(Role.APPLICATION_SERVICE, Role.PRIMARY_PORT))));
        building.useCaseImplementations().forEach(type -> result.put(type, building.useCaseImplementation(type)));
        building.outboundPorts().forEach(type -> result.put(type, building.outboundPort(type,
            List.of(Role.SECONDARY_PORT))));
        building.repositories().keySet().forEach(type -> result.put(type, building.outboundPort(type,
            List.of(Role.SECONDARY_PORT))));
        result.putAll(building.commandCandidates());
        building.serviceCandidates().forEach(result::putIfAbsent);
        building.ignoredCandidates(result).forEach(result::putIfAbsent);
        for (final TypeRef type : building.application()) {
            if (!result.containsKey(type)) {
                dataType(building, type, result);
            }
        }
        for (final TypeRef type : building.adapters()) {
            result.put(type, adapter(building, type));
        }
        for (final TypeRef type : outside ? building.primaryAdaptersOutside() : List.<TypeRef>of()) {
            result.put(type, RoleCandidate.of(type, List.of(Role.PRIMARY_ADAPTER), null, List.of(
                building.packageEvidence(type), Evidence.OUTSIDE_ADAPTER_PACKAGE)));
        }
        return result;
    }

    /**
     * Data types: in the model package every type, outside of it records. Identities are values, read models (a
     * reading port returns them or their name says so) are read models as in the profile hexagonal, helpers are
     * ignored.
     */
    private static void dataType(final HexagonalCandidates building, final TypeRef type,
            final Map<TypeRef, RoleCandidate> result) {
        final TypeInfo info = building.facts().info(type);
        final boolean model = building.inModel(type);
        if (!model && info.kind() != TypeKind.RECORD) {
            return;
        }
        final List<Evidence> evidence = new ArrayList<>(List.of(building.packageEvidence(type)));
        final var helper = building.helperSuffix(type);
        final var readModel = building.readModelEvidence(type);
        if (readModel.isPresent() && info.kind() != TypeKind.ENUM) {
            evidence.add(readModel.get());
            result.put(type, RoleCandidate.of(type, List.of(Role.READ_MODEL), null, evidence));
        } else if (helper.isPresent()) {
            evidence.add(Evidence.of(EvidenceKind.NAME_SUFFIX, helper.get()));
            result.put(type, RoleCandidate.of(type, List.of(), null, evidence));
        } else if (info.kind() == TypeKind.RECORD && SignatureFacts.simpleName(type).endsWith("Id")) {
            evidence.add(HexagonalCandidates.kindEvidence(info));
            evidence.add(Evidence.of(EvidenceKind.NAME_SUFFIX, "Id"));
            result.put(type, RoleCandidate.of(type, List.of(Role.VALUE_OBJECT), null, evidence));
        } else {
            if (info.kind() == TypeKind.RECORD) {
                evidence.add(HexagonalCandidates.kindEvidence(info));
            }
            result.put(type, RoleCandidate.of(type, List.of(Role.APPLICATION_MODEL), null, evidence));
        }
    }

    private static RoleCandidate adapter(final HexagonalCandidates building, final TypeRef type) {
        final List<Evidence> evidence = new ArrayList<>(List.of(building.packageEvidence(type)));
        if (building.secondaryAdapters().contains(type)) {
            evidence.add(Evidence.of(EvidenceKind.SUPERTYPE, "implements an outbound port"));
            return RoleCandidate.of(type, List.of(Role.SECONDARY_ADAPTER), null, evidence);
        }
        if (building.primaryAdapters().contains(type)) {
            evidence.add(Evidence.of(EvidenceKind.DEPENDENCY, "calls a use case or serves an inbound interface"));
            return RoleCandidate.of(type, List.of(Role.PRIMARY_ADAPTER), null, evidence);
        }
        return RoleCandidate.of(type, List.of(), null, evidence);
    }
}
