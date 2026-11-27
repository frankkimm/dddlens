package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ContextRelation.Origin;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Declared;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Derived;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.End;
import de.kimmlingen.dddlens.domain.system.SystemFinding.Category;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ApplicationParticipant;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.domain.system.SystemFixtures.BANK_CLIENT;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.ORDERS_API;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.PAYMENTS_CONTROLLER;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.PAYMENT_API;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.PAYMENT_CLIENT;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.api;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.application;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.model;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.op;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.order;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.payment;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.workspace;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("SystemAssembler")
class SystemAssemblerTest {

    private static final SystemAssembler ASSEMBLER = new SystemAssembler(
        List.of(new ConformistRule(), new AnticorruptionLayerRule()));

    private static final ExternalSystem SHOP = new ExternalSystem("shop", ExternalSystem.Kind.FRONTEND, "Web shop");
    private static final ExternalSystem BANK = new ExternalSystem("bank", ExternalSystem.Kind.PARTNER, null);

    private static List<ApplicationInput> both() {
        return List.of(ApplicationInput.analysed("order", order()), ApplicationInput.analysed("payment", payment()));
    }

    @Nested
    @DisplayName("deriving connections from the code")
    class Derivation {

        @Test
        @DisplayName("connects a client with the interface whose operations match")
        void shouldDeriveConnection() {
            final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
                application("payment")), both());

            assertThat(system.participants()).extracting(SystemParticipant::name).containsExactly("order", "payment");
            assertThat(system.interfaceRelations()).singleElement().satisfies(relation -> {
                assertThat(relation.from()).isEqualTo(new End("order", PAYMENT_CLIENT));
                assertThat(relation.to()).isEqualTo(new End("payment", PAYMENT_API));
                assertThat(((Derived) relation.source()).matches())
                    .extracting(InterfaceRelation.OperationMatch::path).containsExactly("/payments");
            });
            assertThat(system.findings()).extracting(SystemFinding::category, SystemFinding::subject)
                .containsExactly(tuple(Category.UNMATCHED_CLIENT, "BankRestClient"),
                    tuple(Category.INTERFACE_WITHOUT_CONSUMER, "com.example.order.api.OrdersApi"));
        }

        @Test
        @DisplayName("gives the same result for another order of the applications")
        void shouldBeIndependentOfOrder() {
            final SystemModel first = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
                application("payment")), both());
            final SystemModel second = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("payment"),
                application("order")), both().reversed());

            assertThat(second).isEqualTo(first);
        }

        @Test
        @DisplayName("uses the own path of the adapter class and the path prefix of the target")
        void shouldUseAdapterPathAndPrefix() {
            final ArchitectureModel prefixed = model(List.of(api(PAYMENT_API, op("pay", "POST", "/ignored", ""))),
                List.of(new InboundAdapterInfo(PAYMENTS_CONTROLLER, List.of(PAYMENT_API), null, null, null,
                    "/payments")),
                List.of());
            final Workspace workspace = workspace(List.of(), List.of(), application("order"),
                application("payment", "/"));

            final SystemModel system = ASSEMBLER.assemble(workspace, List.of(ApplicationInput.analysed("order",
                order()), ApplicationInput.analysed("payment", prefixed)));

            assertThat(system.interfaceRelations()).extracting(relation -> relation.to().type())
                .containsExactly(PAYMENT_API);
        }

        @Test
        @DisplayName("reports a client that matches interfaces of two applications")
        void shouldReportAmbiguousClient() {
            final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
                application("payment"), application("copy")), List.of(ApplicationInput.analysed("order", order()),
                ApplicationInput.analysed("payment", payment()), ApplicationInput.analysed("copy", payment())));

            assertThat(system.interfaceRelations()).isEmpty();
            assertThat(system.findings()).extracting(SystemFinding::category)
                .contains(Category.AMBIGUOUS_CLIENT);
        }

        @Test
        @DisplayName("reports operations without match, clients without endpoints and calls of the own interfaces")
        void shouldReportPartialAndSelfMatches() {
            final ArchitectureModel partial = model(List.of(api(PAYMENT_API, op("pay", "POST", "/payments", ""))),
                List.of(new InboundAdapterInfo(PAYMENTS_CONTROLLER, List.of(PAYMENT_API), null, null, null)),
                List.of(SystemFixtures.outbound(TypeRef.of("com.example.payment.adapter.out.SelfAdapter"),
                    TypeRef.of("com.example.payment.application.SelfPort"),
                    SystemFixtures.client(TypeRef.of("com.example.payment.adapter.out.SelfClient"),
                        TypeRef.of("com.example.payment.client.Any"), op("pay", "POST", "/payments", ""))),
                    SystemFixtures.outbound(TypeRef.of("com.example.payment.adapter.out.PlainAdapter"),
                        TypeRef.of("com.example.payment.application.PlainPort"),
                        new de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse(
                            TypeRef.of("com.example.payment.adapter.out.PlainClient"), List.of(), List.of()))));
            final ArchitectureModel orderWithMore = model(List.of(), List.of(), List.of(SystemFixtures.outbound(
                SystemFixtures.PAYMENT_CLIENT_ADAPTER, SystemFixtures.PAYMENT_PORT,
                SystemFixtures.client(PAYMENT_CLIENT, SystemFixtures.PAYMENT_REQUEST,
                    op("pay", "POST", "/payments", ""), op("refund", "DELETE", "/payments", "/{id}")))));

            final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
                application("payment")), List.of(ApplicationInput.analysed("order", orderWithMore),
                ApplicationInput.analysed("payment", partial)));

            assertThat(system.findings()).extracting(SystemFinding::category, SystemFinding::subject).contains(
                tuple(Category.UNMATCHED_OPERATION, "PaymentRestClient.refund DELETE /payments/{id}"),
                tuple(Category.SELF_CALL, "SelfClient"),
                tuple(Category.NO_HTTP_ENDPOINTS, "PlainClient"));
        }

        @Test
        @DisplayName("shows an application that was not analysed without interfaces and names it in findings")
        void shouldHandleNotAnalysedApplication() {
            final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
                application("payment")), List.of(ApplicationInput.analysed("order", order()),
                ApplicationInput.notAnalysed("payment", "build failed")));

            assertThat(system.participants()).filteredOn(participant -> participant.name().equals("payment"))
                .singleElement().satisfies(participant -> {
                    assertThat(((ApplicationParticipant) participant).analysed()).isFalse();
                    assertThat(((ApplicationParticipant) participant).offered()).isEmpty();
                });
            assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.UNMATCHED_CLIENT)
                .singleElement().extracting(SystemFinding::message).asString().contains("not analysed: payment");
        }
    }

    @Nested
    @DisplayName("declarations of the workspace file")
    class Declarations {

        @Test
        @DisplayName("connect external systems and replace a derived target")
        void shouldApplyDeclarations() {
            final Workspace workspace = workspace(List.of(SHOP, BANK), List.of(
                new DeclaredRelation("shop", "order", null, "OrdersApi", null, null, new SourceLocation(3, 5)),
                new DeclaredRelation("payment", "bank", "BankRestClient", null, RelationKind.CONFORMIST, null, null),
                new DeclaredRelation("order", "bank", PAYMENT_CLIENT.qualifiedName(), null, null, null, null)),
                application("order"), application("payment"));

            final SystemModel system = ASSEMBLER.assemble(workspace, both());

            assertThat(system.interfaceRelations()).extracting(relation -> relation.from().participant(),
                relation -> relation.to().participant(), relation -> relation.to().type(), InterfaceRelation::declared)
                .containsExactly(
                    tuple("order", "bank", null, true),
                    tuple("payment", "bank", null, true),
                    tuple("shop", "order", ORDERS_API, true));
            assertThat(((Declared) system.interfaceRelations().get(2).source()).location())
                .isEqualTo(new SourceLocation(3, 5));
            assertThat(system.findings()).extracting(SystemFinding::category)
                .contains(Category.OVERRIDDEN_DERIVATION).doesNotContain(Category.UNMATCHED_CLIENT);
            assertThat(system.participants()).extracting(SystemParticipant::name)
                .containsExactly("bank", "order", "payment", "shop");
        }

        @Test
        @DisplayName("narrow a declared target application to the interfaces the client matches")
        void shouldMatchWithinDeclaredTarget() {
            final Workspace workspace = workspace(List.of(), List.of(
                new DeclaredRelation("order", "payment", "PaymentRestClient", null, null, null, null)),
                application("order"), application("payment"));

            final SystemModel system = ASSEMBLER.assemble(workspace, both());

            assertThat(system.interfaceRelations()).filteredOn(InterfaceRelation::declared)
                .extracting(relation -> relation.to().type()).containsExactly(PAYMENT_API);
            assertThat(system.findings()).extracting(SystemFinding::category)
                .doesNotContain(Category.OVERRIDDEN_DERIVATION);
        }

        @Test
        @DisplayName("report unknown clients and interfaces as errors and references to not analysed applications")
        void shouldReportUnknownReferences() {
            final Workspace workspace = workspace(List.of(SHOP), List.of(
                new DeclaredRelation("order", "payment", "MissingClient", null, null, null, new SourceLocation(9, 7)),
                new DeclaredRelation("shop", "payment", null, "MissingApi", null, null, null),
                new DeclaredRelation("shop", "order", null, "OrdersApi", null, null, null)),
                application("order"), application("payment"));

            final SystemModel system = ASSEMBLER.assemble(workspace, List.of(
                ApplicationInput.analysed("order", order()), ApplicationInput.analysed("payment", payment())));

            assertThat(system.unknownReferences()).extracting(SystemFinding::message).containsExactly(
                "relation at line 9, column 7: order has no client MissingClient",
                "relation: payment offers no interface MissingApi");
            assertThat(system.count(Severity.ERROR)).isEqualTo(2);

            final SystemModel notAnalysed = ASSEMBLER.assemble(workspace, List.of(
                ApplicationInput.analysed("order", order()), ApplicationInput.notAnalysed("payment", "failed")));
            assertThat(notAnalysed.findings()).extracting(SystemFinding::category)
                .contains(Category.TARGET_NOT_ANALYSED);
        }
    }

    @Nested
    @DisplayName("relationships of the context map")
    class ContextMap {

        @Test
        @DisplayName("suggest the kind from the code and let a declared kind win")
        void shouldSuggestAndDeclareKinds() {
            final Workspace workspace = workspace(List.of(BANK), List.of(
                new DeclaredRelation("payment", "bank", "BankRestClient", null, RelationKind.CUSTOMER_SUPPLIER, null,
                    null)), application("order"), application("payment"));

            final SystemModel system = ASSEMBLER.assemble(workspace, both());

            assertThat(system.contextRelations()).extracting(ContextRelation::downstream, ContextRelation::upstream,
                ContextRelation::kind, ContextRelation::origin).containsExactly(
                    tuple("order", "payment", RelationKind.ANTICORRUPTION_LAYER, Origin.SUGGESTED),
                    tuple("payment", "bank", RelationKind.CUSTOMER_SUPPLIER, Origin.DECLARED));
            assertThat(system.contextRelations().get(0).evidence()).contains(
                "PaymentClientAdapter translates with PaymentMapper");
            assertThat(system.contextRelations().get(1).overridden()).extracting(KindSuggestion::kind)
                .containsExactly(RelationKind.CONFORMIST);
        }

        @Test
        @DisplayName("show no kind for contradicting suggestions and for relationships without signs")
        void shouldReportMissingKinds() {
            final RelationKindRule partnership = (client, model) -> client.client().equals(BANK_CLIENT)
                ? Optional.empty() : Optional.of(new KindSuggestion(RelationKind.PARTNERSHIP, "test", List.of("x")));
            final Workspace workspace = workspace(List.of(SHOP), List.of(
                new DeclaredRelation("shop", "order", null, null, null, null, null)),
                application("order"), application("payment"));

            final SystemModel system = new SystemAssembler(List.of(new AnticorruptionLayerRule(), partnership))
                .assemble(workspace, both());

            assertThat(system.contextRelations()).extracting(ContextRelation::downstream, ContextRelation::origin)
                .containsExactly(tuple("order", Origin.NONE), tuple("shop", Origin.NONE));
            assertThat(system.findings()).extracting(SystemFinding::category, SystemFinding::subject).contains(
                tuple(Category.CONFLICTING_SUGGESTIONS, "order -> payment"),
                tuple(Category.RELATION_WITHOUT_KIND, "shop -> order"));
        }

        @Test
        @DisplayName("count warnings as errors in strict mode")
        void shouldApplyStrictMode() {
            final Workspace strict = new Workspace(SystemFixtures.ROOT.resolve("dddlens-workspace.yaml"),
                List.of(application("order"), application("payment")),
                new SystemSettings(SystemFixtures.ROOT.resolve("system"), false, null, true), null, null);

            final SystemModel system = ASSEMBLER.assemble(strict, both());

            assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.UNMATCHED_CLIENT)
                .extracting(SystemFinding::severity).containsExactly(Severity.ERROR);
            assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.RELATION_WITHOUT_KIND)
                .isEmpty();
        }
    }
}
