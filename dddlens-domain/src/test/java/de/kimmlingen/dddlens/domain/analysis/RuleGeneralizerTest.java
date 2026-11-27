package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RuleGeneralizer")
class RuleGeneralizerTest {

    private static final String BASE = "com.example.shop";
    private static final Evidence PACKAGE = Evidence.of(EvidenceKind.PACKAGE, "domain..");
    private static final Evidence RECORD = Evidence.of(EvidenceKind.TYPE_KIND, "record");

    private final RuleGeneralizer generalizer = new RuleGeneralizer();
    private final TreeMap<TypeRef, TypeInfo> types = new TreeMap<>();
    private final List<RoleCandidate> candidates = new ArrayList<>();

    @Test
    @DisplayName("two similar candidates become one rule with package, kind and name ending")
    void shouldCondenseTwoSimilarCandidates() {
        candidate("application.port.in.PlaceOrderUseCase", TypeKind.INTERFACE, Role.APPLICATION_SERVICE,
            Role.PRIMARY_PORT);
        candidate("application.port.in.FindOrderUseCase", TypeKind.INTERFACE, Role.APPLICATION_SERVICE,
            Role.PRIMARY_PORT);
        candidate("application.port.in.PlaceOrderCommand", TypeKind.RECORD, Role.DOMAIN_COMMAND);
        candidate("application.port.in.CancelOrderCommand", TypeKind.RECORD, Role.DOMAIN_COMMAND);

        final var result = generalize();

        assertThat(result.classes()).isEmpty();
        assertThat(result.rules()).extracting(RuleProposal::id, RuleProposal::packagePattern, RuleProposal::kind,
                RuleProposal::priority)
            .containsExactly(
                org.assertj.core.groups.Tuple.tuple("commands", "application.port.in..", TypeKind.RECORD, 0),
                org.assertj.core.groups.Tuple.tuple("use-cases", "application.port.in..", TypeKind.INTERFACE, 0));
        assertThat(result.rules().get(1).roles()).containsExactly(Role.APPLICATION_SERVICE, Role.PRIMARY_PORT);
        assertThat(result.rules().get(1).matches()).hasSize(2);
        assertThat(result.rules().get(1).evidence()).contains(PACKAGE);
    }

    @Test
    @DisplayName("a name ending distinguishes two groups in the same package and kind")
    void shouldUseNameEnding() {
        candidate("application.port.in.PlaceOrderCommand", TypeKind.RECORD, Role.DOMAIN_COMMAND);
        candidate("application.port.in.CancelOrderCommand", TypeKind.RECORD, Role.DOMAIN_COMMAND);
        query("application.port.in.FindOrderQuery");
        query("application.port.in.ListOrdersQuery");

        final var result = generalize();

        assertThat(result.rules()).extracting(RuleProposal::id, RuleProposal::nameSuffix, RuleProposal::query)
            .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple("commands", "Command", false),
                org.assertj.core.groups.Tuple.tuple("queries", "Query", true));
    }

    @Test
    @DisplayName("a single candidate becomes a single assignment")
    void shouldKeepSingleCandidate() {
        candidate("domain.PricingPolicy", TypeKind.CLASS, Role.DOMAIN_SERVICE);

        final var result = generalize();

        assertThat(result.rules()).isEmpty();
        assertThat(result.classes()).singleElement().satisfies(single -> {
            assertThat(single.type()).isEqualTo(ref("domain.PricingPolicy"));
            assertThat(single.kind()).isEqualTo(TypeKind.CLASS);
            assertThat(single.section()).isEqualTo(RuleSection.DOMAIN);
        });
    }

    @Test
    @DisplayName("candidates with identity or aggregate are always single assignments")
    void shouldKeepDetailsInSingleAssignments() {
        add("domain.Order", TypeKind.CLASS);
        add("domain.Invoice", TypeKind.CLASS);
        candidates.add(RoleCandidate.of(ref("domain.Order"), List.of(Role.AGGREGATE_ROOT),
            RoleDetails.none().withIdentityField("orderId"), List.of(PACKAGE)));
        candidates.add(RoleCandidate.of(ref("domain.Invoice"), List.of(Role.AGGREGATE_ROOT),
            RoleDetails.none().withIdentityField("invoiceId"), List.of(PACKAGE)));
        candidate("application.port.out.OrderRepository", TypeKind.INTERFACE, Role.REPOSITORY);
        candidates.removeLast();
        candidates.add(RoleCandidate.of(ref("application.port.out.OrderRepository"), List.of(Role.REPOSITORY),
            RoleDetails.none().withAggregate(ref("domain.Order")), List.of(PACKAGE)));

        final var result = generalize();

        assertThat(result.rules()).isEmpty();
        assertThat(result.classes()).extracting(ClassProposal::type).containsExactly(
            ref("application.port.out.OrderRepository"), ref("domain.Invoice"), ref("domain.Order"));
        assertThat(result.classes().getFirst().details().aggregate()).isEqualTo(ref("domain.Order"));
    }

    @Test
    @DisplayName("a more special rule in the same package as a general one gets priority 10")
    void shouldGiveSpecialRuleHigherPriority() {
        candidate("domain.Money", TypeKind.RECORD, Role.VALUE_OBJECT);
        candidate("domain.Address", TypeKind.RECORD, Role.VALUE_OBJECT);
        candidate("domain.OrderId", TypeKind.RECORD, Role.IDENTITY);
        candidate("domain.InvoiceId", TypeKind.RECORD, Role.IDENTITY);

        final var result = generalize();

        assertThat(result.classes()).isEmpty();
        assertThat(result.rules()).extracting(RuleProposal::id, RuleProposal::kind, RuleProposal::nameSuffix,
                RuleProposal::priority)
            .containsExactly(
                org.assertj.core.groups.Tuple.tuple("identities", TypeKind.RECORD, "Id", 10),
                org.assertj.core.groups.Tuple.tuple("values", TypeKind.RECORD, null, 0));
        assertThat(result.rules().get(1).matches()).hasSize(4);
    }

    @Test
    @DisplayName("a rule must not hit a type of another role; a narrower description is taken instead")
    void shouldNarrowRuleThatHitsOtherRole() {
        candidate("domain.Money", TypeKind.RECORD, Role.VALUE_OBJECT);
        candidate("domain.Address", TypeKind.RECORD, Role.VALUE_OBJECT);
        candidate("domain.PricingPolicy", TypeKind.CLASS, Role.DOMAIN_SERVICE);
        candidate("domain.DiscountPolicy", TypeKind.CLASS, Role.DOMAIN_SERVICE);

        final var result = generalize();

        assertThat(result.rules()).extracting(RuleProposal::id, RuleProposal::kind, RuleProposal::priority)
            .containsExactly(org.assertj.core.groups.Tuple.tuple("domain-services", TypeKind.CLASS, 0),
                org.assertj.core.groups.Tuple.tuple("values", TypeKind.RECORD, 0));
    }

    @Test
    @DisplayName("a rule must not give a role to a type without candidate")
    void shouldNotHitTypesWithoutCandidate() {
        candidate("domain.Money", TypeKind.RECORD, Role.VALUE_OBJECT);
        candidate("domain.Address", TypeKind.RECORD, Role.VALUE_OBJECT);
        add("domain.Unknown", TypeKind.RECORD);

        final var result = generalize();

        assertThat(result.rules()).isEmpty();
        assertThat(result.classes()).hasSize(2);
    }

    @Test
    @DisplayName("exempt types may be hit, single assignments of other roles too")
    void shouldAllowExemptTypesAndSingles() {
        candidate("domain.Money", TypeKind.RECORD, Role.VALUE_OBJECT);
        candidate("domain.Address", TypeKind.RECORD, Role.VALUE_OBJECT);
        add("domain.Marked", TypeKind.RECORD);
        candidate("domain.OrderPlaced", TypeKind.RECORD, Role.DOMAIN_EVENT);

        final var result = generalizer.generalize(facts(), candidates, Set.of(ref("domain.Marked")));

        assertThat(result.rules()).singleElement().satisfies(rule -> {
            assertThat(rule.id()).isEqualTo("values");
            assertThat(rule.matches()).contains(ref("domain.Marked"), ref("domain.OrderPlaced"));
        });
        assertThat(result.classes()).extracting(ClassProposal::type).containsExactly(ref("domain.OrderPlaced"));
    }

    @Test
    @DisplayName("ignored types become a rule without roles")
    void shouldCondenseIgnoredTypes() {
        add("application.model.OrderBuilder", TypeKind.CLASS);
        add("application.model.LineBuilder", TypeKind.CLASS);
        candidates.add(RoleCandidate.of(ref("application.model.OrderBuilder"), List.of(), null, List.of(PACKAGE)));
        candidates.add(RoleCandidate.of(ref("application.model.LineBuilder"), List.of(), null, List.of(PACKAGE)));

        final var result = generalize();

        assertThat(result.rules()).singleElement().satisfies(rule -> {
            assertThat(rule.id()).isEqualTo("ignored");
            assertThat(rule.ignore()).isTrue();
            assertThat(rule.section()).isEqualTo(RuleSection.IGNORED);
            assertThat(rule.confidence()).isEqualTo(Confidence.LOW);
        });
    }

    @Test
    @DisplayName("identifiers are unique; equal input in another order gives equal output")
    void shouldBeDeterministicWithUniqueIds() {
        candidate("domain.order.Money", TypeKind.RECORD, Role.VALUE_OBJECT);
        candidate("domain.order.Address", TypeKind.RECORD, Role.VALUE_OBJECT);
        candidate("domain.order.OrderPolicy", TypeKind.CLASS, Role.DOMAIN_SERVICE);
        candidate("domain.billing.Amount", TypeKind.CLASS, Role.VALUE_OBJECT);
        candidate("domain.billing.Currency", TypeKind.CLASS, Role.VALUE_OBJECT);
        add("domain.Other", TypeKind.CLASS);

        final var first = generalize();
        Collections.reverse(candidates);
        final var second = generalize();

        assertThat(first).isEqualTo(second);
        assertThat(first.rules()).extracting(RuleProposal::id).doesNotHaveDuplicates().contains("values", "values-2");
    }

    @Test
    @DisplayName("package patterns and name endings are formed from the segments and CamelCase words")
    void shouldFormPatternsAndEndings() {
        assertThat(RuleGeneralizer.patterns("application.port.in"))
            .containsExactly("application..", "application.port..", "application.port.in..");
        assertThat(RuleGeneralizer.patterns("")).isEmpty();
        assertThat(RuleGeneralizer.suffixes(ref("application.PlaceOrderUseCase"),
            List.of(Evidence.of(EvidenceKind.NAME_SUFFIX, "UseCase"), Evidence.of(EvidenceKind.NAME_SUFFIX, "Port"))))
            .containsExactly("Case", "UseCase");
        assertThat(RuleGeneralizer.suffixes(ref("api.HTTPClient"), List.of())).containsExactly("Client");
        assertThat(RuleGeneralizer.suffixes(ref("domain.Money"), List.of())).isEmpty();
    }

    @Test
    @DisplayName("a common supertype can carry a rule when package, kind and ending do not")
    void shouldUseSupertype() {
        add("adapter.in.OrderResource", TypeKind.CLASS, ref("api.Resource"));
        add("adapter.in.CustomerEndpoint", TypeKind.CLASS, ref("api.Resource"));
        add("adapter.in.Helper", TypeKind.CLASS);
        add("api.Resource", TypeKind.INTERFACE);
        candidates.add(RoleCandidate.of(ref("adapter.in.OrderResource"), List.of(Role.PRIMARY_ADAPTER), null,
            List.of(Evidence.of(EvidenceKind.SUPERTYPE, "Resource"))));
        candidates.add(RoleCandidate.of(ref("adapter.in.CustomerEndpoint"), List.of(Role.PRIMARY_ADAPTER), null,
            List.of(Evidence.of(EvidenceKind.SUPERTYPE, "Resource"))));

        final var result = generalize();

        assertThat(result.rules()).singleElement().satisfies(rule -> {
            assertThat(rule.id()).isEqualTo("primary-adapters");
            assertThat(rule.supertype()).isEqualTo(ref("api.Resource"));
            assertThat(rule.pattern()).isEqualTo("adapter.in.. class extends Resource");
        });
    }

    private RuleGeneralizer.Generalization generalize() {
        return generalizer.generalize(facts(), candidates, Set.of());
    }

    private TypeFacts facts() {
        return TypeFacts.of(BASE, types, List.of());
    }

    private void candidate(final String name, final TypeKind kind, final Role... roles) {
        add(name, kind);
        candidates.add(RoleCandidate.of(ref(name), List.of(roles), null, List.of(PACKAGE, RECORD)));
    }

    private void query(final String name) {
        add(name, TypeKind.RECORD);
        candidates.add(RoleCandidate.of(ref(name), List.of(Role.DOMAIN_COMMAND),
            new RoleDetails(null, null, null, null, null, true, null, null, null, null), List.of(PACKAGE, RECORD)));
    }

    private void add(final String name, final TypeKind kind, final TypeRef... supertypes) {
        types.put(ref(name), TypeInfo.of(ref(name), kind, supertypes));
    }

    private static TypeRef ref(final String name) {
        return TypeRef.of(BASE + "." + name);
    }
}
