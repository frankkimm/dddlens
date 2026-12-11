package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Compares the effective roles of two role models of the same types: the one of the existing configuration and the
 * one of the proposal. Every type in one of the two scopes counts, except enums. Per type the pair of DDD and
 * hexagonal role is compared; ignored and without role are values of their own. A type outside a scope counts as
 * ignored there, because it needs no role; without role means open: in scope, not ignored, no role. Details of
 * equal roles are listed apart and do not lower the agreement.
 */
public final class ProposalComparison {

    /**
     * Compares the role models.
     *
     * @param existing role model of the existing configuration
     * @param proposed role model of the proposal
     * @return population, matches and deviations
     */
    public ComparisonResult compare(final ArchitectureModel existing, final ArchitectureModel proposed) {
        Objects.requireNonNull(existing, "existing");
        Objects.requireNonNull(proposed, "proposed");
        final SortedSet<TypeRef> population = new TreeSet<>();
        for (final TypeInfo info : existing.types().values()) {
            if (info.kind() != TypeKind.ENUM && (inPackages(existing, info.type()) || inPackages(proposed,
                info.type()))) {
                population.add(info.type());
            }
        }
        int matching = 0;
        final List<RoleDeviation> deviations = new ArrayList<>();
        final List<DetailDeviation> details = new ArrayList<>();
        for (final TypeRef type : population) {
            final ComparedRoles before = roles(existing, type);
            final ComparedRoles after = roles(proposed, type);
            if (before.agreesWith(after)) {
                matching++;
                details.addAll(detailDeviations(type, existing.rolesOf(type), proposed.rolesOf(type)));
            } else {
                deviations.add(new RoleDeviation(type, before, after));
            }
        }
        return new ComparisonResult(population.size(), matching, deviations, details);
    }

    /**
     * The effective roles of a type in a model: its roles, ignored (by scope, class or rule) or none.
     *
     * @param model the model
     * @param type  the type
     * @return the compared value
     */
    static ComparedRoles roles(final ArchitectureModel model, final TypeRef type) {
        final ResolvedRoles resolved = model.rolesOf(type);
        if (!resolved.isEmpty()) {
            final List<Role> roles = Stream.of(resolved.ddd(), resolved.hexagonal()).filter(Objects::nonNull)
                .map(ResolvedRole::role).toList();
            final Set<String> sources = Stream.of(resolved.ddd(), resolved.hexagonal()).filter(Objects::nonNull)
                .map(role -> source(role.effective().source())).collect(Collectors.toCollection(TreeSet::new));
            return ComparedRoles.of(roles, String.join(", ", sources));
        }
        if (model.scope().isIgnored(type)) {
            return ComparedRoles.ignored("scope");
        }
        if (!model.scope().requiresRole(type)) {
            return ComparedRoles.ignored("outside scope");
        }
        // A type that needs a role but is not reported as unassigned is ignored by a rule; otherwise it is open.
        return model.findings().stream().anyMatch(finding -> unassigned(finding, type)) ? ComparedRoles.none()
            : ComparedRoles.ignored("rule");
    }

    private static boolean unassigned(final Finding finding, final TypeRef type) {
        return finding.category() == FindingCategory.UNASSIGNED_IN_SCOPE && type.equals(finding.type());
    }

    private static boolean inPackages(final ArchitectureModel model, final TypeRef type) {
        return model.scope().packages().stream().anyMatch((PackagePattern pattern) -> pattern.matches(
            type.packageName()));
    }

    private static String source(final RoleSource source) {
        return switch (source.kind()) {
            case YAML_RULE -> "rule " + source.ref();
            case YAML_CLASS -> "classes";
            case HEURISTIC -> "inherited";
            case CONVENTION -> "convention " + source.ref();
            case CODE_MARKER_DLC, JMOLECULES -> "code";
        };
    }

    private static List<DetailDeviation> detailDeviations(final TypeRef type, final ResolvedRoles existing,
            final ResolvedRoles proposed) {
        final RoleDetails before = existing.ddd() == null ? RoleDetails.none() : existing.ddd().details();
        final RoleDetails after = proposed.ddd() == null ? RoleDetails.none() : proposed.ddd().details();
        final List<DetailDeviation> result = new ArrayList<>();
        compare(result, type, "identity", before.identityField(), after.identityField());
        compare(result, type, "identityOf", text(before.identityOf()), text(after.identityOf()));
        compare(result, type, "aggregate", text(before.aggregate()), text(after.aggregate()));
        compare(result, type, "projectionOf", text(before.projectionOf()), text(after.projectionOf()));
        compare(result, type, "readsFrom", text(before.readsFrom()), text(after.readsFrom()));
        compare(result, type, "writesTo", text(before.writesTo()), text(after.writesTo()));
        return result;
    }

    private static void compare(final List<DetailDeviation> result, final TypeRef type, final String detail,
            final String before, final String after) {
        final String a = before == null ? "" : before;
        final String b = after == null ? "" : after;
        if (!a.equals(b)) {
            result.add(new DetailDeviation(type, detail, a, b));
        }
    }

    private static String text(final TypeRef type) {
        return type == null ? null : type.qualifiedName();
    }

    private static String text(final SortedSet<TypeRef> types) {
        return types.stream().map(TypeRef::qualifiedName).collect(Collectors.joining(", "));
    }
}
