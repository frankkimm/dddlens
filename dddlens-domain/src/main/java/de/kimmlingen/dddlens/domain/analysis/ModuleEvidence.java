package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.ExternalDependency;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.ModuleFacts;
import de.kimmlingen.dddlens.domain.module.ModuleInfo;
import de.kimmlingen.dddlens.domain.module.ModuleLayer;
import de.kimmlingen.dddlens.domain.module.ModuleLayerService;
import de.kimmlingen.dddlens.domain.module.ModuleRuleService;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Adds the signs of the Maven modules to the proposed roles: the name of the module (weak) and its libraries (strong)
 * speak for the layer of the role. A web framework speaks for inbound adapters; persistence, messaging and HTTP
 * clients for outbound adapters; no framework in a module all other analysed modules depend on for the domain. A
 * sign against the layer of the role stands beside the others and lowers the confidence by one step.
 */
public final class ModuleEvidence {

    private static final Set<LibraryGroup> OUTBOUND = Set.of(LibraryGroup.PERSISTENCE, LibraryGroup.MESSAGING,
        LibraryGroup.HTTP_CLIENT);

    private final ConfidenceRule confidence = new ConfidenceRule();

    /**
     * Adds the signs.
     *
     * @param candidates   the proposed roles
     * @param moduleOfType the module of each analysed type
     * @param facts        the modules with their dependencies and libraries; without at least two analysed modules
     *                     nothing changes
     * @return the candidates with the signs of their modules
     */
    public List<RoleCandidate> apply(final List<RoleCandidate> candidates, final Map<TypeRef, String> moduleOfType,
            final ModuleFacts facts) {
        if (!facts.active()) {
            return candidates;
        }
        final List<RoleCandidate> result = new ArrayList<>();
        for (final RoleCandidate candidate : candidates) {
            final Optional<ModuleLayer> layer = layerOf(candidate.roles());
            final Optional<ModuleInfo> module = Optional.ofNullable(moduleOfType.get(candidate.type()))
                .flatMap(facts::module);
            if (layer.isEmpty() || module.isEmpty()) {
                result.add(candidate);
                continue;
            }
            result.add(withSigns(candidate, layer.get(), module.get(), facts));
        }
        return result;
    }

    /**
     * Tells per type the layer its Maven module suggests: by its libraries, otherwise by its name. The profiles use
     * it where the package of a type names no layer.
     *
     * @param moduleOfType the module of each analysed type
     * @param facts        the modules with their dependencies and libraries
     * @return the layer by type; empty with fewer than two analysed modules
     */
    public Map<TypeRef, ModuleLayer> hints(final Map<TypeRef, String> moduleOfType, final ModuleFacts facts) {
        final Map<TypeRef, ModuleLayer> hints = new HashMap<>();
        if (!facts.active()) {
            return hints;
        }
        final Map<String, Optional<ModuleLayer>> byModule = new HashMap<>();
        moduleOfType.forEach((type, name) -> byModule.computeIfAbsent(name, key -> facts.module(key)
            .flatMap(module -> libraryLayer(module, facts).map(Sign::layer)
                .or(() -> ModuleRuleService.suggested(module.name()))))
            .ifPresent(layer -> hints.put(type, layer)));
        return hints;
    }

    private RoleCandidate withSigns(final RoleCandidate candidate, final ModuleLayer layer, final ModuleInfo module,
            final ModuleFacts facts) {
        final List<Evidence> evidence = new ArrayList<>(candidate.evidence());
        boolean contradicted = false;
        final Optional<ModuleLayer> byName = ModuleRuleService.suggested(module.name());
        if (byName.isPresent()) {
            evidence.add(new Evidence(EvidenceKind.MODULE_NAME, module.name(), byName.get() == layer ? null
                : "suggests " + byName.get().name()));
            contradicted = byName.get() != layer;
        }
        final Optional<Sign> byLibrary = libraryLayer(module, facts);
        if (byLibrary.isPresent()) {
            final Sign sign = byLibrary.get();
            evidence.add(new Evidence(EvidenceKind.MODULE_LIBRARY, sign.value(), sign.layer() == layer ? null
                : "suggests " + sign.layer().name()));
            contradicted |= sign.layer() != layer;
        }
        if (evidence.size() == candidate.evidence().size()) {
            return candidate;
        }
        final List<Evidence> supporting = evidence.stream().filter(sign -> sign.detail() == null
            || !sign.detail().startsWith("suggests ")).toList();
        final Confidence rated = confidence.rate(supporting.isEmpty() ? candidate.evidence() : supporting);
        final Confidence result = contradicted ? lower(rated) : rated;
        return new RoleCandidate(candidate.type(), candidate.roles(), candidate.details(), evidence, result);
    }

    /**
     * The layer the libraries of a module speak for, with the value of the sign.
     */
    static Optional<Sign> libraryLayer(final ModuleInfo module, final ModuleFacts facts) {
        final Set<LibraryGroup> groups = module.external().stream().map(ExternalDependency::group)
            .collect(Collectors.toSet());
        final String web = coordinates(module, Set.of(LibraryGroup.WEB));
        final String outbound = coordinates(module, OUTBOUND);
        if (groups.contains(LibraryGroup.WEB) && outbound.isEmpty()) {
            return Optional.of(new Sign(ModuleLayer.INBOUND_ADAPTER, web));
        }
        if (!outbound.isEmpty() && !groups.contains(LibraryGroup.WEB)) {
            return Optional.of(new Sign(ModuleLayer.OUTBOUND_ADAPTER, outbound));
        }
        final boolean noFramework = groups.stream().noneMatch(LibraryGroup::blockedInDomain);
        final List<String> others = facts.modules().stream().filter(ModuleInfo::analysed).map(ModuleInfo::name)
            .filter(name -> !name.equals(module.name())).toList();
        final Set<String> users = facts.dependencies().stream().filter(dependency -> dependency.to()
            .equals(module.name())).map(dependency -> dependency.from()).collect(Collectors.toSet());
        if (noFramework && !others.isEmpty() && dependsTransitively(others, module.name(), facts)
            && !users.isEmpty()) {
            return Optional.of(new Sign(ModuleLayer.DOMAIN, "no framework, used by all modules"));
        }
        return Optional.empty();
    }

    private static boolean dependsTransitively(final List<String> modules, final String target,
            final ModuleFacts facts) {
        for (final String module : modules) {
            final Set<String> reached = new HashSet<>();
            final Deque<String> open = new ArrayDeque<>(List.of(module));
            while (!open.isEmpty()) {
                final String current = open.pop();
                facts.dependencies().stream().filter(dependency -> dependency.from().equals(current))
                    .map(dependency -> dependency.to()).filter(reached::add).forEach(open::push);
            }
            if (!reached.contains(target)) {
                return false;
            }
        }
        return true;
    }

    private static String coordinates(final ModuleInfo module, final Set<LibraryGroup> wanted) {
        return module.external().stream().filter(library -> wanted.contains(library.group()))
            .map(ExternalDependency::coordinate).sorted().collect(Collectors.joining(", "));
    }

    private static Optional<ModuleLayer> layerOf(final List<Role> roles) {
        final Optional<ModuleLayer> adapter = roles.stream()
            .filter(role -> role == Role.PRIMARY_ADAPTER || role == Role.SECONDARY_ADAPTER).findFirst()
            .flatMap(ModuleLayerService::layerOf);
        return adapter.isPresent() ? adapter : roles.stream().map(ModuleLayerService::layerOf)
            .flatMap(Optional::stream).findFirst();
    }

    private static Confidence lower(final Confidence confidence) {
        return confidence == Confidence.HIGH ? Confidence.MEDIUM : Confidence.LOW;
    }

    /**
     * What the libraries of a module speak for.
     *
     * @param layer the layer
     * @param value the libraries or the reason
     */
    record Sign(ModuleLayer layer, String value) {
    }
}
