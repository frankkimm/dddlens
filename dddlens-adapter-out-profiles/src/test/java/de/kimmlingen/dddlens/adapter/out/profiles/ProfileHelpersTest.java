package de.kimmlingen.dddlens.adapter.out.profiles;

import de.kimmlingen.dddlens.adapter.out.profiles.PackageSegments.Area;
import de.kimmlingen.dddlens.domain.analysis.Evidence;
import de.kimmlingen.dddlens.domain.analysis.EvidenceKind;
import de.kimmlingen.dddlens.domain.analysis.RoleCandidate;
import de.kimmlingen.dddlens.domain.analysis.TypeFacts;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.adapter.out.profiles.FactsBuilder.ref;
import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Helpers of the profiles")
class ProfileHelpersTest {

    @Test
    @DisplayName("recognises areas, directions and patterns from the package segments")
    void shouldRecogniseSegments() {
        assertThat(PackageSegments.area("domain.order")).isEqualTo(Area.DOMAIN);
        assertThat(PackageSegments.area("core")).isEqualTo(Area.DOMAIN);
        assertThat(PackageSegments.area("application.model")).isEqualTo(Area.APPLICATION);
        assertThat(PackageSegments.area("infrastructure.jpa")).isEqualTo(Area.ADAPTER);
        assertThat(PackageSegments.area("api.rest")).isEqualTo(Area.OTHER);
        assertThat(PackageSegments.area("")).isEqualTo(Area.OTHER);
        assertThat(PackageSegments.has("application.port.in", PackageSegments.INBOUND)).isTrue();
        assertThat(PackageSegments.has("in.port", PackageSegments.INBOUND)).isFalse();
        assertThat(PackageSegments.root("application.port.in")).isEqualTo("application..");
        assertThat(PackageSegments.root("")).isEmpty();
        assertThat(PackageSegments.segments("")).isEmpty();
    }

    @Test
    @DisplayName("forms the common pattern of packages and stops at the segment of the direction")
    void shouldFormCommonPattern() {
        assertThat(PackageSegments.commonPattern(List.of("adapter.in.rest", "adapter.in.web"),
            PackageSegments.INBOUND)).isEqualTo("adapter.in..");
        assertThat(PackageSegments.commonPattern(List.of("adapter.in.rest"), PackageSegments.INBOUND))
            .isEqualTo("adapter.in..");
        assertThat(PackageSegments.commonPattern(List.of("api.rest.model"), Set.of())).isEqualTo("api.rest.model..");
        assertThat(PackageSegments.commonPattern(List.of("adapter.x", "domain.y"), Set.of())).isNull();
        assertThat(PackageSegments.commonPattern(List.of(), Set.of())).isNull();
    }

    @Test
    @DisplayName("reads loading and saving, single methods and identity fields from the signatures")
    void shouldReadSignatures() {
        final TypeFacts facts = new FactsBuilder()
            .type("domain.Order", TypeKind.CLASS).field("domain.Order", "orderId", "domain.OrderId")
            .field("domain.Order", "billing", "domain.InvoiceId")
            .type("domain.OrderId", TypeKind.RECORD).type("domain.InvoiceId", TypeKind.RECORD)
            .type("domain.OrderRepository", TypeKind.INTERFACE)
            .method("domain.OrderRepository", "save", "void", null, "domain.Order")
            .method("domain.OrderRepository", "find", "java.util.List",
                "java.util.List<com.example.shop.domain.Order>", "java.lang.String")
            .build();
        final var repository = facts.info(ref("domain.OrderRepository"));

        assertThat(SignatureFacts.loadsAndSaves(repository, ref("domain.Order"))).isTrue();
        assertThat(SignatureFacts.loadsAndSaves(repository, ref("domain.OrderId"))).isFalse();
        assertThat(SignatureFacts.singleMethod(repository)).isFalse();
        assertThat(SignatureFacts.identityField(facts.info(ref("domain.Order")), Set.of(ref("domain.OrderId"),
            ref("domain.InvoiceId")))).hasValueSatisfying(field -> assertThat(field.name()).isEqualTo("orderId"));
        assertThat(SignatureFacts.identityField(facts.info(ref("domain.Order")), Set.of())).isEmpty();
        assertThat(SignatureFacts.simpleName(ref("domain.Order"))).isEqualTo("Order");
    }

    @Test
    @DisplayName("tells stateless classes, framework-free types, subtypes and inbound annotations apart")
    void shouldClassifyTypes() {
        final TypeFacts facts = new FactsBuilder()
            .type("domain.Policy", TypeKind.CLASS)
            .type("domain.Holder", TypeKind.CLASS).field("domain.Holder", "name", "java.lang.String")
            .field("domain.Holder", "log", "org.slf4j.Logger")
            .type("domain.Calculator", TypeKind.CLASS).field("domain.Calculator", "policy", "domain.Policy")
            .type("domain.Annotated", TypeKind.CLASS).annotate("domain.Annotated", "jakarta.persistence.Entity")
            .type("api.OrdersApi", TypeKind.INTERFACE).annotate("api.OrdersApi", "jakarta.ws.rs.Path")
            .type("adapter.in.OrdersController", TypeKind.CLASS, "api.OrdersApi")
            .build();
        final SignatureFacts signatures = new SignatureFacts(facts, ProfileTestHints.JAVA);

        assertThat(signatures.facts()).isSameAs(facts);
        assertThat(signatures.stateless(facts.info(ref("domain.Policy")))).isTrue();
        assertThat(signatures.stateless(facts.info(ref("domain.Calculator")))).isTrue();
        assertThat(signatures.stateless(facts.info(ref("domain.Holder")))).isFalse();
        assertThat(signatures.frameworkFree(facts.info(ref("domain.Holder")))).isTrue();
        assertThat(signatures.frameworkFree(facts.info(ref("domain.Annotated")))).isFalse();
        assertThat(signatures.subtypes(ref("api.OrdersApi"))).containsExactly(ref("adapter.in.OrdersController"));
        assertThat(signatures.inboundAnnotated(facts.info(ref("adapter.in.OrdersController")))).isTrue();
        assertThat(signatures.inboundAnnotated(facts.info(ref("domain.Policy")))).isFalse();
        assertThat(SignatureFacts.hasFieldOf(facts.info(ref("domain.Calculator")), Set.of(ref("domain.Policy"))))
            .isTrue();
    }

    @Test
    @DisplayName("measures the coverage of a scope and leaves out roles from the code")
    void shouldMeasureCoverage() {
        final TypeFacts facts = new FactsBuilder()
            .type("domain.Money", TypeKind.RECORD).type("domain.Marked", TypeKind.CLASS)
            .type("domain.Open", TypeKind.CLASS).type("domain.Kind", TypeKind.ENUM)
            .codeRole("domain.Marked").build();
        final RoleCandidate money = RoleCandidate.of(ref("domain.Money"), List.of(Role.VALUE_OBJECT), null,
            List.of(Evidence.of(EvidenceKind.PACKAGE, "domain..")));
        final RoleCandidate marked = RoleCandidate.of(ref("domain.Marked"), List.of(Role.ENTITY), null,
            List.of(Evidence.of(EvidenceKind.PACKAGE, "domain..")));

        assertThat(ProfileSupport.typesInScope(facts, List.of("domain.."))).hasSize(3);
        assertThat(ProfileSupport.coverage(facts, List.of("domain.."), Map.of(money.type(), money), List.of()))
            .isEqualTo(2.0 / 3);
        assertThat(ProfileSupport.coverage(facts, List.of("application.."), Map.of(), List.of())).isZero();
        assertThat(ProfileSupport.withoutCodeRoles(facts, Map.of(money.type(), money, marked.type(), marked)))
            .containsExactly(money);
    }
}
