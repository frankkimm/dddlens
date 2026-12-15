package de.kimmlingen.dddlens.application.rolemodel.service;

import de.kimmlingen.dddlens.application.analysis.port.out.ArchitectureProfilePort;
import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.domain.analysis.AnalysisStatus;
import de.kimmlingen.dddlens.domain.analysis.Confidence;
import de.kimmlingen.dddlens.domain.analysis.Evidence;
import de.kimmlingen.dddlens.domain.analysis.ProfileSelection;
import de.kimmlingen.dddlens.domain.analysis.RoleCandidate;
import de.kimmlingen.dddlens.domain.analysis.TypeFacts;
import de.kimmlingen.dddlens.domain.convention.Convention;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.Scope;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The convention {@code profileRules}: the roles the architecture profile proposes hold without an entry in the
 * configuration, for the types in scope that no other source decides. The profile is the one the configuration names,
 * otherwise the one that fits the application best, as in the analysis.
 */
public final class ProfileConventionService {

    private final List<ArchitectureProfilePort> profiles;

    private final ProfileSelection selection = new ProfileSelection();

    // the assessment of the profiles depends on the types, not on what else decides them; a run asks for it while
    // building the model, for the report and for checking the entries the profile covers, so the last one is kept
    private Proposal last;

    /**
     * Creates the service.
     *
     * @param profiles the architecture profiles; empty for none, then the convention gives no roles
     */
    public ProfileConventionService(final List<ArchitectureProfilePort> profiles) {
        this.profiles = List.copyOf(Objects.requireNonNull(profiles, "profiles"));
    }

    /**
     * The roles of the profile for the types no other source decides.
     *
     * @param profile    the chosen profile; empty without profiles
     * @param assignments the roles, each with the convention as source
     * @param findings    notes on roles given, e.g. an inbound adapter outside the packages of adapters
     */
    public record Result(String profile, List<RoleAssignment> assignments, List<Finding> findings) {

        /** No profile, no roles. */
        public static final Result NONE = new Result("", List.of(), List.of());

        /**
         * Copies the lists.
         *
         * @param profile     the profile; {@code null} becomes empty
         * @param assignments the roles; {@code null} becomes empty
         * @param findings    the notes; {@code null} becomes empty
         */
        public Result {
            profile = profile == null ? "" : profile;
            assignments = assignments == null ? List.of() : List.copyOf(assignments);
            findings = findings == null ? List.of() : List.copyOf(findings);
        }
    }

    /**
     * Proposes the roles of the profile.
     *
     * @param inventory   the types of the application
     * @param basePackage base package
     * @param codeRoles   types with a role from the code, which the profiles take as given
     * @param forced      profile named in the configuration; {@code null} to choose the best one
     * @param scope       scope of the configuration
     * @param decided     types another source gives a role or ignores
     * @return the profile and the roles for the types in scope without role
     */
    public Result roles(final TypeInventory inventory, final String basePackage, final Set<TypeRef> codeRoles,
            final String forced, final Scope scope, final Set<TypeRef> decided) {
        if (profiles.isEmpty() || inventory.types().isEmpty()) {
            return Result.NONE;
        }
        final Proposal proposal = proposal(inventory, basePackage, codeRoles, forced);
        final ProfileSelection.Selection selected = proposal.selected();
        final RoleSource source = RoleSource.of(RoleSourceKind.CONVENTION,
            Convention.PROFILE_RULES.id() + ":" + selected.profile());
        final List<RoleAssignment> assignments = new ArrayList<>();
        final List<Finding> findings = new ArrayList<>();
        for (final RoleCandidate candidate : proposal.candidates()) {
            if (decided.contains(candidate.type()) || !scope.requiresRole(candidate.type())
                || (selected.status() != AnalysisStatus.COMPLETE && !candidate.reaches(Confidence.HIGH))) {
                continue;
            }
            for (final Role role : candidate.roles()) {
                assignments.add(new RoleAssignment(candidate.type(), role, candidate.details(), source));
            }
            if (candidate.roles().contains(Role.PRIMARY_ADAPTER)
                && candidate.evidence().contains(Evidence.OUTSIDE_ADAPTER_PACKAGE)) {
                findings.add(Finding.of(FindingCategory.ADAPTER_OUTSIDE_PACKAGE, candidate.type(),
                    candidate.type().qualifiedName()));
            }
        }
        return new Result(selected.profile(), assignments, findings);
    }

    /** The chosen profile and its candidates, computed once for the same types, base package and code roles. */
    private synchronized Proposal proposal(final TypeInventory inventory, final String basePackage,
            final Set<TypeRef> codeRoles, final String forced) {
        final Proposal kept = last;
        if (kept != null && kept.inventory() == inventory && Objects.equals(kept.basePackage(), basePackage)
            && kept.codeRoles().equals(codeRoles) && Objects.equals(kept.forced(), forced)) {
            return kept;
        }
        final TypeFacts facts = TypeFacts.of(basePackage, inventory.types(), codeRoles);
        final ProfileSelection.Selection selected = selection.select(profiles.stream()
            .map(profile -> profile.assess(facts)).toList(), forced);
        final ArchitectureProfilePort profile = profiles.stream()
            .filter(candidate -> candidate.name().equals(selected.profile())).findFirst().orElseThrow();
        final Proposal computed = new Proposal(inventory, basePackage, Set.copyOf(codeRoles), forced, selected,
            profile.propose(facts).candidates());
        last = computed;
        return computed;
    }

    /** An assessment of the profiles with what it was made for. */
    private record Proposal(TypeInventory inventory, String basePackage, Set<TypeRef> codeRoles, String forced,
            ProfileSelection.Selection selected, List<RoleCandidate> candidates) {
    }
}
