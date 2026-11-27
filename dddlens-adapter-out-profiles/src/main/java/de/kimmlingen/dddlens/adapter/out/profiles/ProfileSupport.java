package de.kimmlingen.dddlens.adapter.out.profiles;

import de.kimmlingen.dddlens.domain.analysis.RoleCandidate;
import de.kimmlingen.dddlens.domain.analysis.TypeFacts;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Shared steps of the profiles: the types in a proposed scope and the share of them that gets a role.
 */
public final class ProfileSupport {

    private ProfileSupport() {
    }

    /**
     * Types in a proposed scope that need a role: no enums or annotations, no nested anonymous types.
     *
     * @param facts the types of the application
     * @param scope package patterns relative to the base package
     * @return the types, sorted
     */
    public static Set<TypeRef> typesInScope(final TypeFacts facts, final List<String> scope) {
        final List<PackagePattern> patterns = scope.stream()
            .map(pattern -> PackagePattern.relativeTo(facts.basePackage(), pattern)).toList();
        final Set<TypeRef> result = new TreeSet<>();
        for (final TypeInfo info : facts.types().values()) {
            if (info.kind() != TypeKind.ENUM && info.kind() != TypeKind.ANNOTATION
                && patterns.stream().anyMatch(pattern -> pattern.matches(info.type().packageName()))) {
                result.add(info.type());
            }
        }
        return result;
    }

    /**
     * Share of the types in scope that get a role: from a candidate, from the code or by inheritance.
     *
     * @param facts      the types of the application
     * @param scope      package patterns relative to the base package
     * @param candidates the candidates of the profile
     * @param inherited  types that get their role from an interface
     * @return the coverage, {@code 0} without types in scope
     */
    public static double coverage(final TypeFacts facts, final List<String> scope,
            final Map<TypeRef, RoleCandidate> candidates, final Collection<TypeRef> inherited) {
        final Set<TypeRef> types = typesInScope(facts, scope);
        if (types.isEmpty()) {
            return 0;
        }
        final long covered = types.stream().filter(type -> candidates.containsKey(type)
            || facts.codeRoles().contains(type) || inherited.contains(type)).count();
        return (double) covered / types.size();
    }

    /**
     * Drops the candidates of types whose role comes from the code.
     *
     * @param facts      the types of the application
     * @param candidates the candidates
     * @return the candidates of the other types
     */
    public static List<RoleCandidate> withoutCodeRoles(final TypeFacts facts,
            final Map<TypeRef, RoleCandidate> candidates) {
        return candidates.values().stream().filter(candidate -> !facts.codeRoles().contains(candidate.type()))
            .toList();
    }
}
