package de.kimmlingen.dddlens.domain.correction;

import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.AssignPartClass;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.RemoveClassEntry;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.UpsertClassEntry;
import de.kimmlingen.dddlens.domain.correction.Correction.AssignPart;
import de.kimmlingen.dddlens.domain.correction.Correction.AssignRole;
import de.kimmlingen.dddlens.domain.correction.Correction.Exclude;
import de.kimmlingen.dddlens.domain.correction.Correction.RemoveAssignment;
import de.kimmlingen.dddlens.domain.correction.Rejection.Code;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Policy of corrections")
class CorrectionPolicyTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");
    private static final TypeRef ORDER_ID = TypeRef.of("com.example.domain.OrderId");
    private static final TypeRef REPOSITORY = TypeRef.of("com.example.application.OrderRepository");

    private final CorrectionPolicy policy = new CorrectionPolicy();

    @Nested
    @DisplayName("assigning a role")
    class AssigningARole {

        @Test
        @DisplayName("gives a single assignment with the role and its details")
        void shouldAssignARole() {
            final CorrectionPolicy.Decision decision = policy.decide(AssignRole.of(ORDER, Role.AGGREGATE_ROOT,
                Map.of("identity", "number")), facts(ORDER).fields(Map.of("number", ORDER_ID)).build());

            assertThat(decision.accepted()).isTrue();
            assertThat(decision.change()).isEqualTo(new UpsertClassEntry(ORDER, List.of(Role.AGGREGATE_ROOT), false,
                new TreeMap<>(Map.of("identity", "number")), null));
        }

        @Test
        @DisplayName("takes a field typed with an identity or a field id without a named identity")
        void shouldFindTheIdentityField() {
            assertThat(policy.decide(AssignRole.of(ORDER, Role.AGGREGATE_ROOT, null), facts(ORDER)
                .fields(Map.of("key", ORDER_ID)).identities(ORDER_ID).build()).accepted()).isTrue();
            assertThat(policy.decide(AssignRole.of(ORDER, Role.ENTITY, null), facts(ORDER)
                .fields(Map.of("id", TypeRef.of("java.lang.Long"))).build()).accepted()).isTrue();
        }

        @Test
        @DisplayName("rejects an aggregate root without an identity field or with one the type does not have")
        void shouldRejectAMissingIdentity() {
            assertThat(policy.decide(AssignRole.of(ORDER, Role.AGGREGATE_ROOT, null), facts(ORDER)
                .fields(Map.of("name", TypeRef.of("java.lang.String"))).build()).rejection())
                .isEqualTo(new Rejection(Code.MISSING_IDENTITY, "identity"));
            assertThat(policy.decide(AssignRole.of(ORDER, Role.AGGREGATE_ROOT, Map.of("identity", "number")),
                facts(ORDER).fields(Map.of("id", ORDER_ID)).build()).rejection())
                .isEqualTo(new Rejection(Code.MISSING_IDENTITY, "identity"));
        }

        @Test
        @DisplayName("lets a repository manage an existing aggregate only")
        void shouldCheckTheAggregateOfARepository() {
            final CorrectionFacts facts = facts(REPOSITORY).aggregates(ORDER).build();

            assertThat(policy.decide(AssignRole.of(REPOSITORY, Role.REPOSITORY, Map.of("aggregate",
                ORDER.qualifiedName())), facts).accepted()).isTrue();
            assertThat(policy.decide(AssignRole.of(REPOSITORY, Role.REPOSITORY, Map.of("aggregate",
                ORDER_ID.qualifiedName())), facts).rejection())
                .isEqualTo(new Rejection(Code.UNKNOWN_AGGREGATE, "aggregate"));
            assertThat(policy.decide(AssignRole.of(REPOSITORY, Role.REPOSITORY, null), facts).rejection())
                .isEqualTo(new Rejection(Code.UNKNOWN_AGGREGATE, "aggregate"));
        }

        @Test
        @DisplayName("rejects a role of a family whose role comes from the code")
        void shouldRejectACodeRole() {
            final CorrectionFacts facts = facts(ORDER).codeRoles(Role.AGGREGATE_ROOT).build();

            assertThat(policy.decide(AssignRole.of(ORDER, Role.VALUE_OBJECT, null), facts).rejection())
                .isEqualTo(new Rejection(Code.CODE_ROLE, "role"));
            assertThat(policy.decide(AssignRole.of(ORDER, Role.SECONDARY_PORT, null), facts).accepted()).isTrue();
        }

        @Test
        @DisplayName("rejects no role, two roles of one family and details the role does not have")
        void shouldRejectWrongRoles() {
            final CorrectionFacts facts = facts(ORDER).build();

            assertThat(policy.decide(new AssignRole(ORDER, List.of(), null), facts).rejection())
                .isEqualTo(new Rejection(Code.NO_ROLE, "role"));
            assertThat(policy.decide(new AssignRole(ORDER, List.of(Role.VALUE_OBJECT, Role.ENTITY), null), facts)
                .rejection()).isEqualTo(new Rejection(Code.CONFLICTING_ROLES, "role"));
            assertThat(policy.decide(AssignRole.of(ORDER, Role.VALUE_OBJECT, Map.of("identity", "id")), facts)
                .rejection()).isEqualTo(new Rejection(Code.UNKNOWN_DETAIL, "identity"));
        }

        @Test
        @DisplayName("drops empty details")
        void shouldDropEmptyDetails() {
            assertThat(AssignRole.of(ORDER, Role.VALUE_OBJECT, Map.of("identity", " ")).details()).isEmpty();
        }
    }

    @Test
    @DisplayName("writes no entry for a role the conventions give the type already, but one for another role")
    void shouldWriteOnlyDeviations() {
        final TypeRef service = TypeRef.of("com.example.application.OrderService");
        final CorrectionFacts facts = facts(service).conventionRoles(Role.APPLICATION_SERVICE).build();

        assertThat(policy.decide(new AssignRole(service, List.of(Role.APPLICATION_SERVICE), new TreeMap<>()), facts)
            .rejection()).isEqualTo(new Rejection(Code.BY_CONVENTION, "role"));
        assertThat(policy.decide(new AssignRole(service, List.of(Role.DOMAIN_SERVICE), new TreeMap<>()), facts)
            .change()).isEqualTo(new UpsertClassEntry(service, List.of(Role.DOMAIN_SERVICE), false, new TreeMap<>(), null));
    }

    @Test
    @DisplayName("excludes a type unless it has a role from the code")
    void shouldExcludeAType() {
        assertThat(policy.decide(new Exclude(ORDER), facts(ORDER).build()).change())
            .isEqualTo(new UpsertClassEntry(ORDER, List.of(), true, null, null));
        assertThat(policy.decide(new Exclude(ORDER), facts(ORDER).codeRoles(Role.ENTITY).build()).rejection())
            .isEqualTo(new Rejection(Code.CODE_ROLE, "role"));
    }

    @Test
    @DisplayName("puts a type into an existing part only")
    void shouldAssignAPart() {
        final CorrectionFacts facts = facts(ORDER).parts("Ordering").build();

        assertThat(policy.decide(new AssignPart(ORDER, "Ordering"), facts).change())
            .isEqualTo(new AssignPartClass("Ordering", ORDER));
        assertThat(policy.decide(new AssignPart(ORDER, "Billing"), facts).rejection())
            .isEqualTo(new Rejection(Code.UNKNOWN_PART, "part"));
    }

    @Test
    @DisplayName("removes a single assignment only if there is one")
    void shouldRemoveAnAssignment() {
        assertThat(policy.decide(new RemoveAssignment(ORDER), facts(ORDER).singleEntry().build()).change())
            .isEqualTo(new RemoveClassEntry(ORDER));
        assertThat(policy.decide(new RemoveAssignment(ORDER), facts(ORDER).build()).rejection())
            .isEqualTo(new Rejection(Code.NO_ENTRY, null));
    }

    @Test
    @DisplayName("rejects a type that is not in the model")
    void shouldRejectAnUnknownType() {
        final CorrectionFacts unknown = new CorrectionFacts(ORDER, false, null, false, null, null, null, null);

        assertThat(policy.decide(new Exclude(ORDER), unknown).rejection())
            .isEqualTo(new Rejection(Code.UNKNOWN_TYPE, null));
    }

    @Test
    @DisplayName("has exactly one of change and rejection")
    void shouldHaveOneOutcome() {
        assertThatThrownBy(() -> new CorrectionPolicy.Decision(null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(new UpsertClassEntry(ORDER, null, true, null, null).withComment("adopted from analysis")
            .comment()).isEqualTo("adopted from analysis");
    }

    private static FactsBuilder facts(final TypeRef type) {
        return new FactsBuilder(type);
    }

    /** Facts of a known type, by default without code roles, entry, fields and parts. */
    private static final class FactsBuilder {

        private final TypeRef type;
        private List<Role> codeRoles = List.of();
        private boolean singleEntry;
        private Map<String, TypeRef> fields = Map.of();
        private final TreeSet<TypeRef> identities = new TreeSet<>();
        private final TreeSet<TypeRef> aggregates = new TreeSet<>();
        private Set<String> parts = Set.of();
        private List<Role> conventionRoles = List.of();

        FactsBuilder(final TypeRef type) {
            this.type = type;
        }

        FactsBuilder codeRoles(final Role... roles) {
            codeRoles = List.of(roles);
            return this;
        }

        FactsBuilder singleEntry() {
            singleEntry = true;
            return this;
        }

        FactsBuilder fields(final Map<String, TypeRef> values) {
            fields = values;
            return this;
        }

        FactsBuilder identities(final TypeRef... types) {
            identities.addAll(List.of(types));
            return this;
        }

        FactsBuilder aggregates(final TypeRef... types) {
            aggregates.addAll(List.of(types));
            return this;
        }

        FactsBuilder parts(final String... names) {
            parts = Set.of(names);
            return this;
        }

        FactsBuilder conventionRoles(final Role... roles) {
            conventionRoles = List.of(roles);
            return this;
        }

        CorrectionFacts build() {
            return new CorrectionFacts(type, true, codeRoles, singleEntry, new TreeMap<>(fields), identities,
                aggregates, parts, conventionRoles);
        }
    }
}
