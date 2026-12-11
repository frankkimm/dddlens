package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceContext;
import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("YamlRoleSourceAdapter")
class YamlRoleSourceAdapterTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");
    private static final TypeRef ORDER_ID = TypeRef.of("com.example.domain.OrderId");
    private static final TypeRef MONEY = TypeRef.of("com.example.domain.Money");
    private static final TypeRef MAPPER = TypeRef.of("com.example.domain.mapper.MoneyMapper");
    private static final TypeRef BASE = TypeRef.of("com.example.domain.BaseEvent");
    private static final TypeRef PLACED = TypeRef.of("com.example.domain.OrderPlaced");

    @Test
    @DisplayName("assigns roles from classes and rules with their sources and reports orphans")
    void shouldContributeAssignments() {
        final var configuration = new DddlensConfiguration(1, "com.example", new DddlensConfiguration.ScopeConfig(
            List.of("domain.."), List.of("..mapper.."), null), null, null,
            List.of(
                new DddlensConfiguration.RuleConfig("ids", "domain..", TypeKind.RECORD, "Id", null,
                    List.of(Role.IDENTITY), 10, false, false),
                new DddlensConfiguration.RuleConfig("values", "domain..", TypeKind.RECORD, null, null,
                    List.of(Role.VALUE_OBJECT), 0, false, false),
                new DddlensConfiguration.RuleConfig("events", "domain..", null, null, "domain.BaseEvent",
                    List.of(Role.DOMAIN_EVENT), 0, false, false),
                new DddlensConfiguration.RuleConfig("nothing", "infrastructure..", null, null, null,
                    List.of(Role.ENTITY), 0, false, false)),
            List.of(
                new DddlensConfiguration.ClassConfig("domain.Order", List.of(Role.AGGREGATE_ROOT), "orderId", null,
                    null, null, null, null, null, null, false, false),
                new DddlensConfiguration.ClassConfig("domain.Missing", List.of(Role.ENTITY), null, null, null, null,
                    null, null, null, null, false, false)),
            null, null, null);
        final var inventory = TypeInventory.of(List.of(
            TypeInfo.of(ORDER, TypeKind.CLASS),
            TypeInfo.of(ORDER_ID, TypeKind.RECORD),
            TypeInfo.of(MONEY, TypeKind.RECORD),
            TypeInfo.of(MAPPER, TypeKind.RECORD),
            TypeInfo.of(BASE, TypeKind.ABSTRACT_CLASS),
            TypeInfo.of(PLACED, TypeKind.CLASS, BASE)));

        final var result = new YamlRoleSourceAdapter()
            .contribute(new SourceContext(configuration, inventory, new AnalysisInput(null, null)));

        assertThat(result.assignments()).extracting(RoleAssignment::type, RoleAssignment::role)
            .contains(
                org.assertj.core.groups.Tuple.tuple(ORDER, Role.AGGREGATE_ROOT),
                org.assertj.core.groups.Tuple.tuple(ORDER_ID, Role.IDENTITY),
                org.assertj.core.groups.Tuple.tuple(ORDER_ID, Role.VALUE_OBJECT),
                org.assertj.core.groups.Tuple.tuple(MONEY, Role.VALUE_OBJECT),
                org.assertj.core.groups.Tuple.tuple(PLACED, Role.DOMAIN_EVENT))
            .noneMatch(tuple -> tuple.toList().contains(MAPPER));
        assertThat(result.assignments()).filteredOn(assignment -> assignment.type().equals(ORDER)).singleElement()
            .satisfies(assignment -> {
                assertThat(assignment.source().kind()).isEqualTo(RoleSourceKind.YAML_CLASS);
                assertThat(assignment.details().identityField()).isEqualTo("orderId");
            });
        assertThat(result.assignments()).filteredOn(assignment -> assignment.role() == Role.IDENTITY).singleElement()
            .satisfies(assignment -> assertThat(assignment.source().priority()).isEqualTo(10));
        assertThat(result.findings()).extracting(Finding::category).containsOnly(FindingCategory.ORPHAN_CONFIG_ENTRY);
        assertThat(result.findings()).extracting(finding -> finding.arguments().getFirst())
            .containsExactlyInAnyOrder("classes[domain.Missing]", "rule nothing");
    }
    @Test
    @DisplayName("ignoring rules exempt types and suppress roles of rules with lower priority only")
    void shouldCollectTypesOfIgnoringRules() {
        final var configuration = new DddlensConfiguration(1, "com.example", new DddlensConfiguration.ScopeConfig(
            List.of("domain.."), null, null), null, null,
            List.of(
                new DddlensConfiguration.RuleConfig("values", "domain..", TypeKind.RECORD, null, null,
                    List.of(Role.VALUE_OBJECT), 0, false, false),
                new DddlensConfiguration.RuleConfig("helpers", "domain..", TypeKind.RECORD, "Builder", null,
                    List.of(), 5, false, true),
                new DddlensConfiguration.RuleConfig("ids", "domain..", TypeKind.RECORD, "Id", null,
                    List.of(Role.IDENTITY), 10, false, false),
                new DddlensConfiguration.RuleConfig("id-helpers", "domain..", TypeKind.RECORD, "Id", null,
                    List.of(), 0, false, true)),
            List.of(), null, null, null);
        final TypeRef builder = TypeRef.of("com.example.domain.MoneyBuilder");
        final var inventory = TypeInventory.of(List.of(
            TypeInfo.of(ORDER, TypeKind.CLASS),
            TypeInfo.of(MONEY, TypeKind.RECORD),
            TypeInfo.of(builder, TypeKind.RECORD),
            TypeInfo.of(ORDER_ID, TypeKind.RECORD)));

        final var result = new YamlRoleSourceAdapter()
            .contribute(new SourceContext(configuration, inventory, new AnalysisInput(null, null)));

        assertThat(result.assignments()).extracting(RoleAssignment::type, RoleAssignment::role)
            .containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple(MONEY, Role.VALUE_OBJECT),
                org.assertj.core.groups.Tuple.tuple(ORDER_ID, Role.VALUE_OBJECT),
                org.assertj.core.groups.Tuple.tuple(ORDER_ID, Role.IDENTITY));
        assertThat(result.ignored()).containsExactlyInAnyOrder(builder, ORDER_ID);
    }
}
