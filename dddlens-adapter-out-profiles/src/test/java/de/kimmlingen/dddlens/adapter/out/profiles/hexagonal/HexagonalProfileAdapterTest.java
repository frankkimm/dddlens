package de.kimmlingen.dddlens.adapter.out.profiles.hexagonal;

import de.kimmlingen.dddlens.adapter.out.profiles.FactsBuilder;
import de.kimmlingen.dddlens.adapter.out.profiles.ProfileTestHints;
import de.kimmlingen.dddlens.domain.analysis.ProfileAssessment;
import de.kimmlingen.dddlens.domain.analysis.ProfileCharacteristic;
import de.kimmlingen.dddlens.domain.analysis.ProfileProposal;
import de.kimmlingen.dddlens.domain.analysis.RoleCandidate;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.adapter.out.profiles.FactsBuilder.ref;
import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("HexagonalProfileAdapter")
class HexagonalProfileAdapterTest {

    private final HexagonalProfileAdapter profile = new HexagonalProfileAdapter(ProfileTestHints.JAVA);

    @Test
    @DisplayName("proposes identities, values, aggregates, entities, events and domain services in the domain")
    void shouldProposeDomainRoles() {
        final Map<TypeRef, RoleCandidate> candidates = candidates(shop());

        assertThat(roles(candidates, "domain.OrderId")).containsExactly(Role.IDENTITY);
        assertThat(roles(candidates, "domain.OrderLineId")).containsExactly(Role.IDENTITY);
        assertThat(roles(candidates, "domain.Money")).containsExactly(Role.VALUE_OBJECT);
        assertThat(roles(candidates, "domain.Order")).containsExactly(Role.AGGREGATE_ROOT);
        assertThat(candidates.get(ref("domain.Order")).details().identityField()).isEqualTo("orderId");
        assertThat(roles(candidates, "domain.OrderLine")).containsExactly(Role.ENTITY);
        assertThat(roles(candidates, "domain.OrderPlaced")).containsExactly(Role.DOMAIN_EVENT);
        assertThat(roles(candidates, "domain.PricingPolicy")).containsExactly(Role.DOMAIN_SERVICE);
        assertThat(roles(candidates, "domain.error.OrderException")).isEmpty();
        assertThat(candidates.get(ref("domain.error.OrderException")).ignore()).isTrue();
    }

    @Test
    @DisplayName("proposes use cases, commands, repositories, outbound services, read models and services")
    void shouldProposeApplicationRoles() {
        final Map<TypeRef, RoleCandidate> candidates = candidates(shop());

        assertThat(roles(candidates, "application.port.in.PlaceOrderUseCase"))
            .containsExactly(Role.APPLICATION_SERVICE);
        assertThat(roles(candidates, "application.port.in.PlaceOrderCommand")).containsExactly(Role.DOMAIN_COMMAND);
        assertThat(candidates.get(ref("application.port.in.FindOrderQuery")).details().query()).isTrue();
        assertThat(roles(candidates, "application.port.out.OrderRepository")).containsExactly(Role.REPOSITORY);
        assertThat(candidates.get(ref("application.port.out.OrderRepository")).details().aggregate())
            .isEqualTo(ref("domain.Order"));
        assertThat(roles(candidates, "application.port.out.PaymentPort")).containsExactly(Role.OUTBOUND_SERVICE);
        assertThat(roles(candidates, "application.model.OrderSummary")).containsExactly(Role.READ_MODEL);
        assertThat(roles(candidates, "application.model.Report")).containsExactly(Role.APPLICATION_MODEL);
        assertThat(roles(candidates, "application.service.PricingService"))
            .containsExactly(Role.APPLICATION_SERVICE);
        assertThat(candidates).doesNotContainKeys(ref("application.usecase.PlaceOrderHandler"),
            ref("adapter.in.rest.OrdersController"), ref("domain.Marked"));
    }

    @Test
    @DisplayName("proposes scope, inheritance and the adapter section")
    void shouldProposeStructure() {
        final ProfileProposal proposal = profile.propose(shop().build());

        assertThat(proposal.structure().scopePackages()).containsExactly("application..", "domain..");
        assertThat(proposal.structure().inheritRoleToSubtypes()).isTrue();
        assertThat(proposal.structure().adapters()).satisfies(adapters -> {
            assertThat(adapters.inPackage()).isEqualTo("adapter.in..");
            assertThat(adapters.outPackage()).isEqualTo("adapter.out..");
            assertThat(adapters.portPackage()).isEqualTo("application.port.out..");
            assertThat(adapters.apiModelPackage()).isEqualTo("api.rest.model");
        });
    }

    @Test
    @DisplayName("rates a hexagonal application with domain model with all characteristics fulfilled")
    void shouldRateHexagonalApplication() {
        final ProfileAssessment assessment = profile.assess(shop().build());

        assertThat(profile.name()).isEqualTo("hexagonal");
        assertThat(assessment.characteristics()).allMatch(ProfileCharacteristic::fulfilled);
        assertThat(assessment.score()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("without use case interfaces the outbound ports are secondary ports")
    void shouldProposeSecondaryPortsWithoutUseCases() {
        final FactsBuilder facts = domain()
            .type("application.OrderQueryPort", TypeKind.INTERFACE)
            .method("application.OrderQueryPort", "find", "application.OrderSummary", null)
            .type("application.OrderSummary", TypeKind.RECORD);

        assertThat(roles(candidates(facts), "application.OrderQueryPort")).containsExactly(Role.SECONDARY_PORT);
        assertThat(profile.propose(facts.build()).structure().inheritRoleToSubtypes()).isFalse();
    }

    @Test
    @DisplayName("without domain package, without aggregate or with framework references the score is 0")
    void shouldRateZeroWithoutDomainModel() {
        final ProfileAssessment noDomain = profile.assess(new FactsBuilder()
            .type("application.port.in.ImportUseCase", TypeKind.INTERFACE).build());
        final ProfileAssessment framework = profile.assess(domain()
            .annotate("domain.Order", "jakarta.persistence.Entity").build());
        final ProfileAssessment noAggregate = profile.assess(new FactsBuilder()
            .type("domain.Money", TypeKind.RECORD).build());

        assertThat(noDomain.score()).isZero();
        assertThat(noDomain.characteristics().getFirst().explanation()).isEqualTo("no domain package");
        assertThat(framework.score()).isZero();
        assertThat(framework.characteristics().getFirst().explanation()).contains("with framework references");
        assertThat(noAggregate.score()).isZero();
    }

    @Test
    @DisplayName("a repository named so may only save its aggregate")
    void shouldRecogniseRepositoryThatOnlySaves() {
        final FactsBuilder facts = domain()
            .type("application.port.out.OrderRepository", TypeKind.INTERFACE)
            .method("application.port.out.OrderRepository", "save", "void", null, "domain.Order");

        final RoleCandidate repository = candidates(facts).get(ref("application.port.out.OrderRepository"));

        assertThat(repository.roles()).containsExactly(Role.REPOSITORY);
        assertThat(repository.evidence()).extracting(sign -> sign.value()).contains("Repository");
    }

    @Test
    @DisplayName("takes the package of an HTTP class next to model and application as package of inbound adapters")
    void shouldProposeInboundAdaptersOutsideTheLayers() {
        final FactsBuilder facts = new FactsBuilder()
            .type("model.Order", TypeKind.CLASS).field("model.Order", "orderId", "model.OrderId")
            .type("model.OrderId", TypeKind.RECORD)
            .type("application.port.in.PlaceOrderUseCase", TypeKind.INTERFACE)
            .method("application.port.in.PlaceOrderUseCase", "execute", "model.OrderId", null, "model.Order")
            .type("web.OrdersController", TypeKind.CLASS).annotate("web.OrdersController", "jakarta.ws.rs.Path")
            .field("web.OrdersController", "orders", "application.port.in.PlaceOrderUseCase");
        final ProfileProposal proposal = profile.propose(facts.build());

        assertThat(proposal.structure().adapters().inPackage()).isEqualTo("web..");
        assertThat(candidates(facts)).doesNotContainKey(ref("web.OrdersController"));
        assertThat(proposal.structure().scopePackages()).doesNotContain("web..");
    }

    private Map<TypeRef, RoleCandidate> candidates(final FactsBuilder facts) {
        return profile.propose(facts.build()).candidates().stream()
            .collect(Collectors.toMap(RoleCandidate::type, Function.identity()));
    }

    private static List<Role> roles(final Map<TypeRef, RoleCandidate> candidates, final String name) {
        return candidates.get(ref(name)).roles();
    }

    private static FactsBuilder domain() {
        return new FactsBuilder()
            .type("domain.Order", TypeKind.CLASS).field("domain.Order", "orderId", "domain.OrderId")
            .type("domain.OrderId", TypeKind.RECORD);
    }

    /** A small shop with domain model, use cases, ports and adapters. */
    static FactsBuilder shop() {
        return domain()
            .field("domain.Order", "lines", "domain.OrderLine").field("domain.Order", "total", "domain.Money")
            .type("domain.OrderLine", TypeKind.CLASS).field("domain.OrderLine", "lineId", "domain.OrderLineId")
            .type("domain.OrderLineId", TypeKind.RECORD)
            .type("domain.Money", TypeKind.RECORD)
            .type("domain.OrderPlaced", TypeKind.RECORD).field("domain.OrderPlaced", "orderId", "domain.OrderId")
            .type("domain.PricingPolicy", TypeKind.CLASS)
            .type("domain.Marked", TypeKind.CLASS).codeRole("domain.Marked")
            .type("domain.error.OrderException", TypeKind.CLASS, "java.lang.RuntimeException")
            .type("application.port.in.PlaceOrderUseCase", TypeKind.INTERFACE)
            .method("application.port.in.PlaceOrderUseCase", "execute", "domain.OrderId", null,
                "application.port.in.PlaceOrderCommand")
            .type("application.port.in.FindOrderUseCase", TypeKind.INTERFACE)
            .method("application.port.in.FindOrderUseCase", "execute", "application.model.OrderSummary", null,
                "application.port.in.FindOrderQuery")
            .type("application.port.in.PlaceOrderCommand", TypeKind.RECORD)
            .type("application.port.in.FindOrderQuery", TypeKind.RECORD)
            .type("application.usecase.PlaceOrderHandler", TypeKind.CLASS, "application.port.in.PlaceOrderUseCase")
            .field("application.usecase.PlaceOrderHandler", "orders", "application.port.out.OrderRepository")
            .type("application.port.out.OrderRepository", TypeKind.INTERFACE)
            .method("application.port.out.OrderRepository", "save", "void", null, "domain.Order")
            .method("application.port.out.OrderRepository", "find", "domain.Order", null, "domain.OrderId")
            .type("application.port.out.OrderQueryPort", TypeKind.INTERFACE)
            .method("application.port.out.OrderQueryPort", "summary", "application.model.OrderSummary", null,
                "domain.OrderId")
            .type("application.port.out.PaymentPort", TypeKind.INTERFACE)
            .method("application.port.out.PaymentPort", "charge", "void", null, "domain.Money")
            .type("application.model.OrderSummary", TypeKind.RECORD)
            .type("application.model.Report", TypeKind.RECORD)
            .type("application.service.PricingService", TypeKind.CLASS)
            .field("application.service.PricingService", "payments", "application.port.out.PaymentPort")
            .type("api.rest.OrdersApi", TypeKind.INTERFACE)
            .method("api.rest.OrdersApi", "place", "api.rest.model.OrderResponse", null)
            .type("api.rest.model.OrderResponse", TypeKind.RECORD)
            .type("adapter.in.rest.OrdersController", TypeKind.CLASS, "api.rest.OrdersApi")
            .field("adapter.in.rest.OrdersController", "place", "application.port.in.PlaceOrderUseCase")
            .type("adapter.out.persistence.OrderPersistenceAdapter", TypeKind.CLASS,
                "application.port.out.OrderRepository")
            .type("adapter.out.payment.PaymentAdapter", TypeKind.CLASS, "application.port.out.PaymentPort");
    }
}
