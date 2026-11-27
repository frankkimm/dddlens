package de.kimmlingen.dddlens.domain.service;

import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PrecedenceRule")
class PrecedenceRuleTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.Order");
    private static final RoleSource DLC = RoleSource.of(RoleSourceKind.CODE_MARKER_DLC, "AggregateRoot");
    private static final RoleSource JMOLECULES = RoleSource.of(RoleSourceKind.JMOLECULES, "@AggregateRoot");
    private static final RoleSource YAML_CLASS = RoleSource.of(RoleSourceKind.YAML_CLASS, "classes[Order]");

    private final PrecedenceRule rule = new PrecedenceRule();

    @Test
    @DisplayName("code marker wins over jMolecules and YAML; conflict with YAML is reported")
    void shouldLetCodeWinAndReportConflict() {
        final var resolution = rule.resolve(List.of(
            RoleAssignment.of(ORDER, Role.VALUE_OBJECT, YAML_CLASS),
            RoleAssignment.of(ORDER, Role.AGGREGATE_ROOT, JMOLECULES),
            RoleAssignment.of(ORDER, Role.AGGREGATE_ROOT, DLC)));

        final var ddd = resolution.roles().get(ORDER).ddd();
        assertThat(ddd.role()).isEqualTo(Role.AGGREGATE_ROOT);
        assertThat(ddd.effective().source()).isEqualTo(DLC);
        assertThat(ddd.overruled()).extracting(RoleAssignment::source).containsExactly(JMOLECULES, YAML_CLASS);
        assertThat(resolution.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.category()).isEqualTo(FindingCategory.CONFLICT_CODE_YAML);
            assertThat(finding.severity()).isEqualTo(Severity.WARNING);
            assertThat(finding.inMode(true).severity()).isEqualTo(Severity.ERROR);
        });
    }

    @Test
    @DisplayName("single YAML assignment wins over pattern rules; higher priority wins among rules")
    void shouldRankYamlSources() {
        final var lowRule = new RoleSource(RoleSourceKind.YAML_RULE, "records", 0);
        final var highRule = new RoleSource(RoleSourceKind.YAML_RULE, "ids", 10);

        final var rulesOnly = rule.resolve(List.of(
            RoleAssignment.of(ORDER, Role.VALUE_OBJECT, lowRule),
            RoleAssignment.of(ORDER, Role.IDENTITY, highRule)));
        assertThat(rulesOnly.roles().get(ORDER).ddd().role()).isEqualTo(Role.IDENTITY);
        assertThat(rulesOnly.findings()).isEmpty();

        final var withClass = rule.resolve(List.of(
            RoleAssignment.of(ORDER, Role.IDENTITY, highRule),
            RoleAssignment.of(ORDER, Role.ENTITY, YAML_CLASS)));
        assertThat(withClass.roles().get(ORDER).ddd().role()).isEqualTo(Role.ENTITY);
        assertThat(withClass.findings()).isEmpty();
    }

    @Test
    @DisplayName("rules with the same highest priority and different roles are ambiguous")
    void shouldReportAmbiguousRules() {
        final var resolution = rule.resolve(List.of(
            RoleAssignment.of(ORDER, Role.VALUE_OBJECT, new RoleSource(RoleSourceKind.YAML_RULE, "a", 5)),
            RoleAssignment.of(ORDER, Role.ENTITY, new RoleSource(RoleSourceKind.YAML_RULE, "b", 5))));

        assertThat(resolution.findings()).singleElement()
            .satisfies(finding -> assertThat(finding.category()).isEqualTo(FindingCategory.AMBIGUOUS_RULES));
    }

    @Test
    @DisplayName("the same role from several sources is no conflict")
    void shouldAcceptSameRoleFromSeveralSources() {
        final var resolution = rule.resolve(List.of(
            RoleAssignment.of(ORDER, Role.AGGREGATE_ROOT, DLC),
            RoleAssignment.of(ORDER, Role.AGGREGATE_ROOT, YAML_CLASS)));

        assertThat(resolution.findings()).isEmpty();
        assertThat(resolution.roles().get(ORDER).ddd().overruled()).hasSize(1);
    }

    @Test
    @DisplayName("DDD and hexagonal roles are resolved independently")
    void shouldResolveFamiliesIndependently() {
        final var useCase = TypeRef.of("com.example.PlaceOrderUseCase");
        final var resolution = rule.resolve(List.of(
            RoleAssignment.of(useCase, Role.APPLICATION_SERVICE, YAML_CLASS),
            RoleAssignment.of(useCase, Role.PRIMARY_PORT, JMOLECULES)));

        final var roles = resolution.roles().get(useCase);
        assertThat(roles.ddd().role()).isEqualTo(Role.APPLICATION_SERVICE);
        assertThat(roles.hexagonal().role()).isEqualTo(Role.PRIMARY_PORT);
        assertThat(resolution.findings()).isEmpty();
    }
}
