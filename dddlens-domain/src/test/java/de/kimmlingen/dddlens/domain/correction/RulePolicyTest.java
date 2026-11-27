package de.kimmlingen.dddlens.domain.correction;

import de.kimmlingen.dddlens.domain.correction.CorrectionPolicy.Decision;
import de.kimmlingen.dddlens.domain.correction.Rejection.Code;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Changes of rules and parts")
class RulePolicyTest {

    private final RulePolicy policy = new RulePolicy();

    private final RulePolicy.Facts facts = new RulePolicy.Facts(List.of(new RulePolicy.Facts.Rule("ids", 10),
        new RulePolicy.Facts.Rule("values", 0)), Set.of("Ordering", "Billing"), Set.of("Billing"));

    @Nested
    @DisplayName("a rule")
    class Rules {

        @Test
        @DisplayName("goes before the first rule with lower priority")
        void shouldPlaceANewRule() {
            assertThat(policy.decide(new RuleChange.AddRule(rule("events", 5)), facts).change())
                .isEqualTo(new ConfigurationChange.InsertRule(1, rule("events", 5), null));
            assertThat(policy.decide(new RuleChange.AddRule(rule("first", 20)), facts).change())
                .isEqualTo(new ConfigurationChange.InsertRule(0, rule("first", 20), null));
            assertThat(policy.decide(new RuleChange.AddRule(rule("last", 0)), facts).change())
                .isEqualTo(new ConfigurationChange.InsertRule(2, rule("last", 0), null));
        }

        @Test
        @DisplayName("is changed and removed at its index")
        void shouldChangeAndRemove() {
            assertThat(policy.decide(new RuleChange.ChangeRule(1, rule("values", 0)), facts).change())
                .isEqualTo(new ConfigurationChange.ReplaceRule(1, rule("values", 0)));
            assertThat(policy.decide(new RuleChange.RemoveRule(0), facts).change())
                .isEqualTo(new ConfigurationChange.RemoveRule(0));
            assertThat(rejection(policy.decide(new RuleChange.RemoveRule(2), facts))).isEqualTo(Code.UNKNOWN_RULE);
            assertThat(rejection(policy.decide(new RuleChange.ChangeRule(-1, rule("x", 0)), facts)))
                .isEqualTo(Code.UNKNOWN_RULE);
        }

        @Test
        @DisplayName("needs a pattern, a role or IGNORE, one role per family and an identifier of its own")
        void shouldRejectWrongRules() {
            assertThat(rejection(policy.decide(new RuleChange.AddRule(new RuleSpec("x", " ", null, null, null,
                List.of(Role.ENTITY), 0, false, false)), facts))).isEqualTo(Code.NO_PATTERN);
            assertThat(rejection(policy.decide(new RuleChange.AddRule(new RuleSpec("x", "domain", null, null, null,
                List.of(), 0, false, false)), facts))).isEqualTo(Code.NO_ROLE);
            assertThat(rejection(policy.decide(new RuleChange.AddRule(new RuleSpec("x", "domain", null, null, null,
                List.of(Role.ENTITY, Role.VALUE_OBJECT), 0, false, false)), facts))).isEqualTo(Code.CONFLICTING_ROLES);
            assertThat(rejection(policy.decide(new RuleChange.AddRule(rule("values", 0)), facts)))
                .isEqualTo(Code.DUPLICATE_ID);
            assertThat(policy.decide(new RuleChange.AddRule(new RuleSpec(null, "util", null, null, null, null, 0,
                false, true)), facts).accepted()).isTrue();
        }
    }

    @Nested
    @DisplayName("a part")
    class Parts {

        @Test
        @DisplayName("is added with name and packages, renamed and removed unless a relation names it")
        void shouldChangeParts() {
            final PartSpec stock = new PartSpec("Stock", List.of("stock.."), null);
            assertThat(policy.decide(new RuleChange.AddPart(stock), facts).change())
                .isEqualTo(new ConfigurationChange.AddPart(stock));
            assertThat(policy.decide(new RuleChange.ChangePart("Ordering", stock), facts).change())
                .isEqualTo(new ConfigurationChange.ChangePart("Ordering", stock));
            assertThat(policy.decide(new RuleChange.RemovePart("Ordering"), facts).change())
                .isEqualTo(new ConfigurationChange.RemovePart("Ordering"));
        }

        @Test
        @DisplayName("rejects missing names and packages, duplicates, unknown parts and parts in relations")
        void shouldRejectWrongParts() {
            assertThat(rejection(policy.decide(new RuleChange.AddPart(new PartSpec(" ", List.of("a"), null)), facts)))
                .isEqualTo(Code.NO_NAME);
            assertThat(rejection(policy.decide(new RuleChange.AddPart(new PartSpec("Stock", List.of(" "), null)),
                facts))).isEqualTo(Code.NO_PACKAGES);
            assertThat(rejection(policy.decide(new RuleChange.AddPart(new PartSpec("Billing", List.of("b"), null)),
                facts))).isEqualTo(Code.DUPLICATE_PART);
            assertThat(rejection(policy.decide(new RuleChange.ChangePart("Ordering", new PartSpec("Billing",
                List.of(), null)), facts))).isEqualTo(Code.DUPLICATE_PART);
            assertThat(rejection(policy.decide(new RuleChange.ChangePart("Stock", new PartSpec("Stock", List.of(),
                null)), facts))).isEqualTo(Code.UNKNOWN_PART);
            assertThat(rejection(policy.decide(new RuleChange.ChangePart("Ordering", new PartSpec(null, List.of(),
                null)), facts))).isEqualTo(Code.NO_NAME);
            assertThat(rejection(policy.decide(new RuleChange.RemovePart("Billing"), facts)))
                .isEqualTo(Code.PART_IN_USE);
            assertThat(rejection(policy.decide(new RuleChange.RemovePart("Stock"), facts)))
                .isEqualTo(Code.UNKNOWN_PART);
        }
    }

    @Test
    @DisplayName("tells which types a rule matches, whose role changes and where it does not take effect")
    void shouldComputeTheImpact() {
        final TypeRef order = TypeRef.of("a.domain.Order");
        final TypeRef line = TypeRef.of("a.domain.OrderLine");
        final TypeRef id = TypeRef.of("a.domain.OrderId");
        final Map<TypeRef, ResolvedRoles> before = Map.of(
            order, roles(order, Role.AGGREGATE_ROOT, RoleSourceKind.YAML_CLASS, "classes[domain.Order]"),
            line, roles(line, Role.VALUE_OBJECT, RoleSourceKind.YAML_RULE, "values"),
            id, roles(id, Role.IDENTITY, RoleSourceKind.JMOLECULES, "Identity"));
        final Map<TypeRef, ResolvedRoles> after = Map.of(
            order, overruled(order, Role.AGGREGATE_ROOT, RoleSourceKind.YAML_CLASS, "classes[domain.Order]"),
            line, roles(line, Role.ENTITY, RoleSourceKind.YAML_RULE, "entities"),
            id, overruled(id, Role.IDENTITY, RoleSourceKind.JMOLECULES, "Identity"));

        final RuleImpact.Impact impact = new RuleImpact().compare(before, after, Map.of(), Map.of(order, "Sales"),
            Set.of(), Set.of("entities"));

        assertThat(impact.hits()).containsExactly(order, id, line);
        assertThat(impact.changed()).containsExactly(
            new RuleImpact.Change(order, List.of(Role.AGGREGATE_ROOT), List.of(Role.AGGREGATE_ROOT), null, "Sales"),
            new RuleImpact.Change(line, List.of(Role.VALUE_OBJECT), List.of(Role.ENTITY), null, null));
        assertThat(impact.notApplied()).containsExactly(
            new RuleImpact.NotApplied(order, RuleImpact.Reason.SINGLE_ENTRY, "classes[domain.Order]"),
            new RuleImpact.NotApplied(id, RuleImpact.Reason.CODE, "Identity"));
        assertThat(new RuleImpact().use(after, "entities")).isEqualTo(new RuleImpact.Use(3, 1));
        assertThat(new RuleImpact().use(Map.of(order, overruled(order, Role.AGGREGATE_ROOT, RoleSourceKind.YAML_RULE,
            "roots")), "entities").shadowed()).isTrue();
    }

    private static ResolvedRoles roles(final TypeRef type, final Role role, final RoleSourceKind kind,
            final String ref) {
        return new ResolvedRoles(new ResolvedRole(RoleAssignment.of(type, role, RoleSource.of(kind, ref)), List.of()),
            null);
    }

    /** The given role takes effect; a rule {@code entities} giving ENTITY is overruled. */
    private static ResolvedRoles overruled(final TypeRef type, final Role role, final RoleSourceKind kind,
            final String ref) {
        return new ResolvedRoles(new ResolvedRole(RoleAssignment.of(type, role, RoleSource.of(kind, ref)),
            List.of(RoleAssignment.of(type, Role.ENTITY, RoleSource.of(RoleSourceKind.YAML_RULE, "entities")))), null);
    }

    private static RuleSpec rule(final String id, final int priority) {
        return new RuleSpec(id, "domain", null, null, null, List.of(Role.VALUE_OBJECT), priority, false, false);
    }

    private static Code rejection(final Decision decision) {
        return decision.rejection().code();
    }
}
