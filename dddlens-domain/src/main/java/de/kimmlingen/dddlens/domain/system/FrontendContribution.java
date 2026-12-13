package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.api.ApiMatch;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.frontend.ApiCall;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Derived;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.End;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.OperationMatch;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Puts the frontends read in a run into the system: each frontend is an application whose clients are its services
 * that call interfaces, and each pair of such a service and an offered interface of a backend is a derived
 * relationship with the operations it uses. An external system of kind frontend with the name of a read frontend is
 * replaced, together with its declared relationships; a finding says so. Only what the match proves is connected.
 */
public final class FrontendContribution {

    /**
     * Adds the frontends.
     *
     * @param system    the system of the applications
     * @param frontends the frontends read and matched
     * @return the system with the frontends
     */
    public SystemModel apply(final SystemModel system, final List<AnalysedFrontend> frontends) {
        return apply(system, frontends, List.of());
    }

    /**
     * Adds the frontends and their relationships of the context map: one per frontend and backend it calls, with
     * the kind the workspace declares, otherwise {@code Conformist} if every call goes through a client generated
     * from the backend's description, otherwise without kind.
     *
     * @param system    the system of the applications
     * @param frontends the frontends read and matched
     * @param declared  the relationships the workspace declares
     * @return the system with the frontends
     */
    public SystemModel apply(final SystemModel system, final List<AnalysedFrontend> frontends,
            final List<DeclaredRelation> declared) {
        if (frontends.isEmpty()) {
            return system;
        }
        final Set<String> names = new LinkedHashSet<>();
        frontends.forEach(frontend -> names.add(frontend.name()));
        final Set<String> replaced = new LinkedHashSet<>();
        final List<SystemParticipant> participants = new ArrayList<>();
        for (final SystemParticipant participant : system.participants()) {
            if (participant instanceof SystemParticipant.ExternalParticipant external
                && external.system().kind() == ExternalSystem.Kind.FRONTEND && names.contains(external.name())) {
                replaced.add(external.name());
            } else if (!names.contains(participant.name())) {
                participants.add(participant);
            }
        }
        final List<InterfaceRelation> relations = new ArrayList<>();
        for (final InterfaceRelation relation : system.interfaceRelations()) {
            if (!replaced.contains(relation.from().participant()) && !replaced.contains(relation.to().participant())) {
                relations.add(relation);
            }
        }
        final List<SystemFinding> findings = new ArrayList<>(system.findings());
        replaced.forEach(name -> findings.add(SystemFinding.of(SystemFinding.Category.FRONTEND_REPLACES_EXTERNAL,
            name, name, "the frontend " + name + " is read from its sources; it replaces the external system of "
                + "the same name and its declared relationships")));
        for (final AnalysedFrontend frontend : frontends) {
            if (!frontend.read()) {
                participants.add(new SystemParticipant.ApplicationParticipant(frontend.name(),
                    String.join("; ", frontend.problems()), List.of(), List.of()));
                findings.add(SystemFinding.of(SystemFinding.Category.FRONTEND_NOT_READ, frontend.name(),
                    frontend.name(), String.join("; ", frontend.problems())));
                continue;
            }
            participants.add(new SystemParticipant.ApplicationParticipant(frontend.name(), null, List.of(),
                clients(frontend)));
            relations.addAll(relations(frontend));
        }
        final List<ContextRelation> context = new ArrayList<>();
        for (final ContextRelation relation : system.contextRelations()) {
            if (!replaced.contains(relation.downstream()) && !replaced.contains(relation.upstream())) {
                context.add(relation);
            }
        }
        for (final AnalysedFrontend frontend : frontends) {
            if (frontend.read()) {
                context.addAll(contextRelations(frontend, declared, findings));
            }
        }
        // an offered interface a frontend uses has a consumer after all; the finding was made without the frontends
        final Set<String> used = new LinkedHashSet<>();
        relations.stream().filter(relation -> names.contains(relation.from().participant())
            && relation.to().type() != null).forEach(relation -> used.add(relation.to().type().qualifiedName()));
        findings.removeIf(finding -> finding.category() == SystemFinding.Category.INTERFACE_WITHOUT_CONSUMER
            && used.contains(finding.subject()));
        return new SystemModel(participants, relations, context.stream().sorted().toList(), findings,
            system.conceptualRelations(), system.channelRelations(), frontends, system.contracts(),
            system.processLinks(), system.deployment(), system.catalog());
    }

    /** Per backend the frontend calls: the relationship of the context map. */
    private static List<ContextRelation> contextRelations(final AnalysedFrontend frontend,
            final List<DeclaredRelation> declared, final List<SystemFinding> findings) {
        final Map<String, List<ApiCall>> byBackend = new LinkedHashMap<>();
        for (final ApiMatch.CallTarget target : frontend.match().calls()) {
            if (target.application() != null && target.operation() != null
                && !target.application().equals(frontend.name())) {
                byBackend.computeIfAbsent(target.application(), backend -> new ArrayList<>()).add(target.call());
            }
        }
        final List<ContextRelation> result = new ArrayList<>();
        byBackend.forEach((backend, calls) -> {
            final RelationKind kind = declared.stream().filter(relation -> relation.from().equals(frontend.name())
                && relation.to().equals(backend)).map(DeclaredRelation::kind).filter(Objects::nonNull).findFirst()
                .orElse(null);
            final long generated = calls.stream().filter(call -> call.operation() != null).count();
            final KindSuggestion suggestion = generated == calls.size() ? new KindSuggestion(RelationKind.CONFORMIST,
                "generatedClient", List.of(generated + " calls through the client generated from the description of "
                    + backend)) : null;
            if (kind != null) {
                result.add(new ContextRelation(frontend.name(), backend, kind, ContextRelation.Origin.DECLARED,
                    List.of(), suggestion == null || suggestion.kind() == kind ? List.of() : List.of(suggestion)));
            } else if (suggestion != null) {
                result.add(new ContextRelation(frontend.name(), backend, suggestion.kind(),
                    ContextRelation.Origin.SUGGESTED, suggestion.evidence(), List.of()));
            } else {
                findings.add(SystemFinding.of(SystemFinding.Category.RELATION_WITHOUT_KIND, frontend.name(),
                    frontend.name() + " -> " + backend, "neither declared nor suggested"));
                result.add(new ContextRelation(frontend.name(), backend, null, ContextRelation.Origin.NONE, List.of(),
                    List.of()));
            }
        });
        return result;
    }

    /** One client per service of the frontend that calls interfaces, with the calls as operations. */
    private static List<UsedInterface> clients(final AnalysedFrontend frontend) {
        final Map<String, List<Operation>> byOwner = new LinkedHashMap<>();
        for (final ApiCall call : frontend.frontend().calls()) {
            if (call.path() == null) {
                continue;
            }
            byOwner.computeIfAbsent(call.owner(), owner -> new ArrayList<>()).add(new Operation(call.member(),
                "void", List.of(), new HttpEndpoint(call.verb(), "", call.path())));
        }
        final List<UsedInterface> clients = new ArrayList<>();
        byOwner.forEach((owner, operations) -> clients.add(new UsedInterface(frontend.name(), TypeRef.of(owner),
            TypeRef.of(owner), operations, List.of())));
        return clients;
    }

    /** The relationships: per service and offered interface of a backend, the operations used. */
    private static List<InterfaceRelation> relations(final AnalysedFrontend frontend) {
        final Map<List<String>, List<OperationMatch>> grouped = new LinkedHashMap<>();
        for (final ApiMatch.CallTarget target : frontend.match().calls()) {
            if (target.application() == null || target.operation() == null) {
                continue;
            }
            final String type = target.endpoint() == null ? null : target.endpoint().type();
            grouped.computeIfAbsent(Arrays.asList(target.call().owner(), target.application(), type),
                key -> new ArrayList<>()).add(new OperationMatch(target.operation().verb(),
                    target.operation().path(), target.call().member(), target.endpoint() == null
                        ? target.operation().id() : target.endpoint().method()));
        }
        final List<InterfaceRelation> relations = new ArrayList<>();
        grouped.forEach((key, matches) -> relations.add(new InterfaceRelation(new End(frontend.name(),
            TypeRef.of(key.get(0))), new End(key.get(1), key.get(2) == null ? null : TypeRef.of(key.get(2))),
            new Derived(matches.stream().distinct().toList()))));
        return relations;
    }
}
