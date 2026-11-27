package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.Scope;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleFamily;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ProposalComparison")
class ProposalComparisonTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");
    private static final TypeRef MONEY = TypeRef.of("com.example.domain.Money");
    private static final TypeRef PORT = TypeRef.of("com.example.application.port.in.PlaceOrderUseCase");
    private static final TypeRef HELPER = TypeRef.of("com.example.application.Helper");
    private static final TypeRef ADAPTER = TypeRef.of("com.example.adapter.OrderAdapter");
    private static final TypeRef KIND = TypeRef.of("com.example.domain.Kind");
    private static final RoleSource RULE = new RoleSource(RoleSourceKind.YAML_RULE, "values", 0);
    private static final RoleSource CLASS = RoleSource.of(RoleSourceKind.YAML_CLASS, "classes[Order]");

    private final ProposalComparison comparison = new ProposalComparison();

    @Test
    @DisplayName("counts equal pairs of roles as matching")
    void shouldMatchEqualRoles() {
        final ArchitectureModel model = model(scope("domain..", "application.."), List.of(), role(ORDER,
            Role.AGGREGATE_ROOT, CLASS), role(MONEY, Role.VALUE_OBJECT, RULE), role(PORT, Role.APPLICATION_SERVICE,
            RULE), role(PORT, Role.PRIMARY_PORT, RULE), role(HELPER, Role.APPLICATION_MODEL, RULE));

        final ComparisonResult result = comparison.compare(model, model);

        assertThat(result.population()).isEqualTo(4);
        assertThat(result.matching()).isEqualTo(4);
        assertThat(result.agreement()).isEqualTo(1.0);
        assertThat(result.deviations()).isEmpty();
    }

    @Test
    @DisplayName("reports another DDD role and another hexagonal role as deviations with their sources")
    void shouldReportOtherRoles() {
        final ArchitectureModel existing = model(scope("domain..", "application.."), List.of(), role(ORDER,
            Role.AGGREGATE_ROOT, CLASS), role(MONEY, Role.VALUE_OBJECT, RULE), role(PORT, Role.APPLICATION_SERVICE,
            RULE), role(HELPER, Role.APPLICATION_MODEL, RULE));
        final ArchitectureModel proposed = model(scope("domain..", "application.."), List.of(), role(ORDER,
            Role.ENTITY, CLASS), role(MONEY, Role.VALUE_OBJECT, RULE), role(PORT, Role.APPLICATION_SERVICE, RULE),
            role(PORT, Role.PRIMARY_PORT, RULE), role(HELPER, Role.APPLICATION_MODEL, RULE));

        final ComparisonResult result = comparison.compare(existing, proposed);

        assertThat(result.matching()).isEqualTo(2);
        assertThat(result.agreement()).isEqualTo(0.5);
        assertThat(result.deviations()).extracting(RoleDeviation::type).containsExactly(PORT, ORDER);
        assertThat(result.deviations().getLast().existing().source()).isEqualTo("classes");
        assertThat(result.deviations().getFirst().proposed().describe())
            .isEqualTo("APPLICATION_SERVICE, PRIMARY_PORT");
        assertThat(result.deviations().getFirst().proposed().source()).isEqualTo("rule values");
    }

    @Test
    @DisplayName("tells ignored, outside the scope and open apart")
    void shouldDistinguishIgnoredAndOpen() {
        final Scope ignoring = new Scope(List.of(PackagePattern.relativeTo("com.example", "domain.."),
            PackagePattern.relativeTo("com.example", "application..")), List.of(), Set.of(HELPER));
        final ArchitectureModel existing = model(ignoring, List.of(Finding.of(FindingCategory.UNASSIGNED_IN_SCOPE,
            MONEY)), role(ORDER, Role.AGGREGATE_ROOT, CLASS));
        final ArchitectureModel proposed = model(scope("domain..", "application.."), List.of(), role(ORDER,
            Role.AGGREGATE_ROOT, CLASS), role(MONEY, Role.VALUE_OBJECT, RULE));

        final ComparisonResult result = comparison.compare(existing, proposed);

        assertThat(ProposalComparison.roles(existing, HELPER)).isEqualTo(ComparedRoles.ignored("scope"));
        assertThat(ProposalComparison.roles(existing, MONEY)).isEqualTo(ComparedRoles.none());
        assertThat(ProposalComparison.roles(proposed, HELPER)).isEqualTo(ComparedRoles.ignored("rule"));
        assertThat(ProposalComparison.roles(proposed, ADAPTER)).isEqualTo(ComparedRoles.ignored("outside scope"));
        assertThat(result.deviations()).extracting(RoleDeviation::type).containsExactly(MONEY);
        assertThat(result.matching()).isEqualTo(3);
    }

    @Test
    @DisplayName("counts types in one of the two scopes only, without enums")
    void shouldCountTypesInEitherScope() {
        final ArchitectureModel existing = model(scope("domain.."), List.of(), role(ORDER, Role.AGGREGATE_ROOT,
            CLASS));
        final ArchitectureModel proposed = model(scope("domain..", "adapter.."), List.of(), role(ORDER,
            Role.AGGREGATE_ROOT, CLASS), role(ADAPTER, Role.SECONDARY_ADAPTER, RULE));

        final ComparisonResult result = comparison.compare(existing, proposed);

        assertThat(result.population()).isEqualTo(3);
        assertThat(result.deviations()).extracting(RoleDeviation::type).containsExactly(ADAPTER);
        assertThat(result.deviations().getFirst().existing().state()).isEqualTo(ComparedRoles.State.IGNORED);
    }

    @Test
    @DisplayName("an empty population agrees fully")
    void shouldAgreeWithoutTypes() {
        final ArchitectureModel model = model(scope("other.."), List.of());

        assertThat(comparison.compare(model, model).agreement()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("lists other details of equal roles apart, without lowering the agreement")
    void shouldListDetailDeviationsApart() {
        final ArchitectureModel existing = model(scope("domain.."), List.of(), role(ORDER, Role.AGGREGATE_ROOT,
            CLASS));
        final ArchitectureModel proposed = model(scope("domain.."), List.of(), new RoleAssignment(ORDER,
            Role.AGGREGATE_ROOT, RoleDetails.none().withIdentityField("orderId"), CLASS));

        final ComparisonResult result = comparison.compare(existing, proposed);

        assertThat(result.deviations()).isEmpty();
        assertThat(result.detailDeviations()).singleElement().satisfies(detail -> {
            assertThat(detail.detail()).isEqualTo("identity");
            assertThat(detail.existing()).isEmpty();
            assertThat(detail.proposed()).isEqualTo("orderId");
        });
    }

    @Test
    @DisplayName("validates the values of the comparison")
    void shouldValidateValues() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new ComparisonResult(1, 2, null, null))
            .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new RoleDeviation(ORDER, ComparedRoles.none(),
            ComparedRoles.none())).isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new ComparedRoles(ComparedRoles.State.NONE,
            List.of(Role.ENTITY), null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(ComparedRoles.ignored("rule").describe()).isEqualTo("ignored");
        assertThat(ComparedRoles.none().describe()).isEqualTo("none");
        assertThat(new DetailDeviation(ORDER, "identity", null, null).existing()).isEmpty();
    }

    private static Scope scope(final String... patterns) {
        return new Scope(java.util.Arrays.stream(patterns).map(pattern -> PackagePattern.relativeTo("com.example",
            pattern)).toList(), List.of(), Set.of());
    }

    private static RoleAssignment role(final TypeRef type, final Role role, final RoleSource source) {
        return RoleAssignment.of(type, role, source);
    }

    private static ArchitectureModel model(final Scope scope, final List<Finding> findings,
            final RoleAssignment... assignments) {
        final TreeMap<TypeRef, TypeInfo> types = new TreeMap<>();
        for (final TypeRef type : List.of(ORDER, MONEY, PORT, HELPER, ADAPTER)) {
            types.put(type, TypeInfo.of(type, TypeKind.CLASS));
        }
        types.put(KIND, TypeInfo.of(KIND, TypeKind.ENUM));
        final TreeMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        final List<RoleAssignment> all = new ArrayList<>(List.of(assignments));
        for (final RoleAssignment assignment : all) {
            final ResolvedRoles current = roles.getOrDefault(assignment.type(), new ResolvedRoles(null, null));
            final ResolvedRole resolved = new ResolvedRole(assignment, null);
            roles.put(assignment.type(), assignment.role().family() == RoleFamily.DDD
                ? new ResolvedRoles(resolved, current.hexagonal()) : new ResolvedRoles(current.ddd(), resolved));
        }
        return new ArchitectureModel(types, roles, null, new TreeSet<>(findings), scope);
    }
}
