package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.api.ApiEndpoint;
import de.kimmlingen.dddlens.domain.api.ApiMatch;
import de.kimmlingen.dddlens.domain.api.ApiOperation;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.frontend.ApiCall;
import de.kimmlingen.dddlens.domain.frontend.FrontendApplication;
import de.kimmlingen.dddlens.domain.frontend.SourceLocation;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Declared;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Derived;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.End;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("FrontendContribution")
class FrontendContributionTest {

    private static final ApiCall CALL = new ApiCall("ApiService", "orders", "GET", "api/orders/{…}", null, null,
        new SourceLocation("src/app/api.service.ts", 12), false);

    private final FrontendContribution contribution = new FrontendContribution();

    @Test
    @DisplayName("replaces the external frontend of the same name and connects the services with the backends")
    void shouldReplaceTheExternalFrontendAndConnect() {
        final SystemModel system = new SystemModel(List.of(
            new SystemParticipant.ApplicationParticipant("shop", null, List.of(), List.of()),
            new SystemParticipant.ExternalParticipant(new ExternalSystem("web", ExternalSystem.Kind.FRONTEND,
                "browser"))), List.of(new InterfaceRelation(new End("web", null), new End("shop", null),
                    new Declared(null))), List.of(), List.of());
        final ApiOperation operation = new ApiOperation("shop", "findOrder", "GET", "/orders/{id}");
        final ApiEndpoint endpoint = new ApiEndpoint("shop", "GET", "/orders/{id}", "com.shop.OrderController",
            "findOrder", "com.shop.OrderApi");
        final AnalysedFrontend web = new AnalysedFrontend("web", new FrontendApplication("web", "typescript-angular",
            List.of(), List.of(), List.of(), List.of(), List.of(CALL), List.of()), Map.of(), new ApiMatch(List.of(
                new ApiMatch.CallTarget(CALL, "shop", operation, endpoint)), List.of(), List.of()), List.of());

        final SystemModel result = contribution.apply(system, List.of(web));

        assertThat(result.participants()).extracting(SystemParticipant::name).containsExactlyInAnyOrder("shop",
            "web");
        assertThat(result.participants()).noneMatch(SystemParticipant.ExternalParticipant.class::isInstance);
        assertThat(result.interfaceRelations()).singleElement().satisfies(relation -> {
            assertThat(relation.from().participant()).isEqualTo("web");
            assertThat(relation.from().typeName()).isEqualTo("ApiService");
            assertThat(relation.to().participant()).isEqualTo("shop");
            assertThat(relation.to().typeName()).isEqualTo("com.shop.OrderApi");
            assertThat(((Derived) relation.source()).matches()).singleElement().satisfies(match -> {
                assertThat(match.clientOperation()).isEqualTo("orders");
                assertThat(match.offeredOperation()).isEqualTo("findOrder");
            });
        });
        assertThat(result.findings()).extracting(SystemFinding::category)
            .containsExactlyInAnyOrder(SystemFinding.Category.FRONTEND_REPLACES_EXTERNAL,
                SystemFinding.Category.RELATION_WITHOUT_KIND);
        assertThat(result.contextRelations()).singleElement().satisfies(relation -> {
            assertThat(relation.downstream()).isEqualTo("web");
            assertThat(relation.upstream()).isEqualTo("shop");
            assertThat(relation.origin()).isEqualTo(ContextRelation.Origin.NONE);
        });
    }

    @Test
    @DisplayName("drops the finding of an interface without consumer that the frontend uses")
    void shouldDropTheUnusedInterfaceTheFrontendUses() {
        final SystemModel system = new SystemModel(List.of(new SystemParticipant.ApplicationParticipant("shop", null,
            List.of(), List.of())), List.of(), List.of(), List.of(SystemFinding.of(
                SystemFinding.Category.INTERFACE_WITHOUT_CONSUMER, "shop", "com.shop.OrderApi", "unused")));
        final ApiOperation operation = new ApiOperation("shop", "findOrder", "GET", "/orders/{id}");
        final ApiEndpoint endpoint = new ApiEndpoint("shop", "GET", "/orders/{id}", "com.shop.OrderController",
            "findOrder", "com.shop.OrderApi");
        final AnalysedFrontend web = new AnalysedFrontend("web", new FrontendApplication("web", "typescript-angular",
            List.of(), List.of(), List.of(), List.of(), List.of(CALL), List.of()), Map.of(), new ApiMatch(List.of(
                new ApiMatch.CallTarget(CALL, "shop", operation, endpoint)), List.of(), List.of()), List.of());

        assertThat(contribution.apply(system, List.of(web)).findings()).extracting(SystemFinding::category)
            .doesNotContain(SystemFinding.Category.INTERFACE_WITHOUT_CONSUMER);
    }

    @Test
    @DisplayName("suggests Conformist for a frontend that calls the backend only through its generated client")
    void shouldSuggestConformistForAGeneratedClient() {
        final ApiCall generated = new ApiCall("OrdersService", "findOrder", "GET", "api/orders/{…}", null,
            "findOrder", new SourceLocation("src/app/api.service.ts", 12), false);

        final SystemModel result = contribution.apply(shop(), List.of(web(generated)));

        assertThat(result.contextRelations()).singleElement().satisfies(relation -> {
            assertThat(relation.kind()).isEqualTo(RelationKind.CONFORMIST);
            assertThat(relation.origin()).isEqualTo(ContextRelation.Origin.SUGGESTED);
            assertThat(relation.evidence()).singleElement().asString().contains("generated");
        });
        assertThat(result.findings()).isEmpty();
    }

    @Test
    @DisplayName("takes the kind the workspace declares for the frontend")
    void shouldTakeTheDeclaredKind() {
        final SystemModel result = contribution.apply(shop(), List.of(web(CALL)), List.of(new DeclaredRelation("web",
            "shop", null, null, RelationKind.CUSTOMER_SUPPLIER, null, null)));

        assertThat(result.contextRelations()).singleElement().satisfies(relation -> {
            assertThat(relation.kind()).isEqualTo(RelationKind.CUSTOMER_SUPPLIER);
            assertThat(relation.origin()).isEqualTo(ContextRelation.Origin.DECLARED);
        });
        assertThat(result.findings()).isEmpty();
    }

    private static SystemModel shop() {
        return new SystemModel(List.of(new SystemParticipant.ApplicationParticipant("shop", null, List.of(),
            List.of())), List.of(), List.of(), List.of());
    }

    private static AnalysedFrontend web(final ApiCall call) {
        final ApiOperation operation = new ApiOperation("shop", "findOrder", "GET", "/orders/{id}");
        return new AnalysedFrontend("web", new FrontendApplication("web", "typescript-angular", List.of(), List.of(),
            List.of(), List.of(), List.of(call), List.of()), Map.of(), new ApiMatch(List.of(new ApiMatch.CallTarget(
                call, "shop", operation, null)), List.of(), List.of()), List.of());
    }

    @Test
    @DisplayName("keeps a frontend that could not be read without connections and says why")
    void shouldKeepAnUnreadFrontendWithoutConnections() {
        final SystemModel result = contribution.apply(new SystemModel(List.of(), List.of(), List.of(), List.of()),
            List.of(new AnalysedFrontend("web", null, Map.of(), null, List.of("no reader knows the project"))));

        assertThat(result.participants()).singleElement().satisfies(participant ->
            assertThat(((SystemParticipant.ApplicationParticipant) participant).failure())
                .isEqualTo("no reader knows the project"));
        assertThat(result.interfaceRelations()).isEmpty();
        assertThat(result.findings()).extracting(SystemFinding::category)
            .containsExactly(SystemFinding.Category.FRONTEND_NOT_READ);
    }
}
