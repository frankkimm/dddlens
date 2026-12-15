package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.UnresolvedInterface;
import de.kimmlingen.dddlens.domain.api.ApiOperation;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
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
import java.util.Map;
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
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.client;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.model;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.op;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.order;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.outbound;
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
        @DisplayName("connects a client with the only application offering all its operations and notes the others")
        void shouldConnectTheApplicationOfferingAllOperations() {
            final TypeRef client = TypeRef.of("com.example.shop.adapter.out.PaymentRestClient");
            final ArchitectureModel shop = model(List.of(), List.of(), List.of(outbound(
                TypeRef.of("com.example.shop.adapter.out.PaymentAdapter"), TypeRef.of("com.example.shop.PaymentPort"),
                client(client, TypeRef.of("com.example.shop.client.Payment"), op("pay", "POST", "/payments", ""),
                    op("refund", "POST", "/payments", "{id}/refund")))));
            final TypeRef ledgerApi = TypeRef.of("com.example.ledger.api.PaymentsApi");
            final ArchitectureModel ledger = model(List.of(api(ledgerApi, op("pay", "POST", "/payments", ""))),
                List.of(new InboundAdapterInfo(TypeRef.of("com.example.ledger.adapter.in.PaymentsResource"),
                    List.of(ledgerApi), null, null, null)), List.of());
            final ArchitectureModel full = model(List.of(api(PAYMENT_API, op("pay", "POST", "/payments", ""),
                op("refund", "POST", "/payments", "{id}/refund"))), List.of(new InboundAdapterInfo(PAYMENTS_CONTROLLER,
                    List.of(PAYMENT_API), null, null, null)), List.of());

            final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("shop"),
                application("ledger"), application("payment")), List.of(ApplicationInput.analysed("shop", shop),
                ApplicationInput.analysed("ledger", ledger), ApplicationInput.analysed("payment", full)));

            assertThat(system.interfaceRelations()).extracting(relation -> relation.to())
                .containsExactly(new End("payment", PAYMENT_API));
            assertThat(system.findings()).extracting(SystemFinding::category).doesNotContain(Category.AMBIGUOUS_CLIENT);
            assertThat(system.findings()).filteredOn(finding -> finding.category()
                == Category.CLIENT_TARGET_BY_COVERAGE).singleElement().satisfies(finding -> {
                    assertThat(finding.severity()).isEqualTo(Severity.INFO);
                    assertThat(finding.message()).isEqualTo("PaymentRestClient is connected with payment, which offers"
                        + " all its 2 operations; it also matches ledger with 1 of 2 operations");
                });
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
        @DisplayName("connects a client outside outbound adapters at the application and names its configuration key")
        void shouldConnectClientOutsideAdapters() {
            final TypeRef stock = TypeRef.of("com.example.branch.client.StockClient");
            final TypeRef reviews = TypeRef.of("com.example.branch.client.ReviewsClient");
            final ArchitectureModel layered = new ArchitectureModel(new java.util.TreeMap<>(), new java.util.TreeMap<>(),
                null, null, null, new de.kimmlingen.dddlens.domain.adapter.AdapterModel(null, List.of(), List.of(),
                    List.of(), null, null, null, List.of(
                        new de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse(stock,
                            List.of(op("pay", "POST", "/payments", "")), List.of(), null, null, null, null, "stock"),
                        new de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse(reviews,
                            List.of(op("reviews", "GET", "/reviews", "{isbn}")), List.of(), null, null, null, null,
                            "reviews")), null, null));

            final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("branch"),
                application("payment")), List.of(ApplicationInput.analysed("branch", layered),
                ApplicationInput.analysed("payment", payment())));

            assertThat(system.interfaceRelations()).singleElement().satisfies(relation -> {
                assertThat(relation.from()).isEqualTo(new End("branch", stock));
                assertThat(relation.from().context()).isNull();
                assertThat(relation.to()).isEqualTo(new End("payment", PAYMENT_API));
            });
            assertThat(system.participants()).filteredOn(participant -> participant.name().equals("branch"))
                .singleElement().satisfies(participant -> assertThat(((ApplicationParticipant) participant).clients())
                    .extracting(UsedInterface::adapter, UsedInterface::configKey)
                    .containsExactly(tuple(reviews, "reviews"), tuple(stock, "stock")));
            assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.UNMATCHED_CLIENT
                && finding.subject().equals("ReviewsClient")).singleElement().satisfies(finding -> {
                    assertThat(finding.severity()).isEqualTo(Severity.WARNING);
                    assertThat(finding.message()).isEqualTo("ReviewsClient (partner system reviews in the"
                        + " configuration) matches no interface in the workspace; declare its target in the workspace"
                        + " file");
                });
            assertThat(system.participants()).extracting(SystemParticipant::name).doesNotContain("reviews");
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

    @Nested
    @DisplayName("clients whose generated interface is missing")
    class CompletedClients {

        private static final String MISSING = "com.example.order.client.PaymentApi";

        /** The order application whose client implements the interface the build would generate. */
        private static ArchitectureModel withoutInterface() {
            final ArchitectureModel order = order();
            final AdapterModel adapters = order.adapters();
            return new ArchitectureModel(order.types(), order.roles(), null, null, null, new AdapterModel(
                adapters.analysedTypes(), adapters.types(), adapters.inbound(), List.of(outbound(
                    SystemFixtures.PAYMENT_CLIENT_ADAPTER, SystemFixtures.PAYMENT_PORT,
                    client(PAYMENT_CLIENT, SystemFixtures.PAYMENT_REQUEST))), adapters.entities(),
                adapters.foreignKeys(), adapters.mappers(), null, null, null, List.of(new UnresolvedInterface(
                    PAYMENT_CLIENT, MISSING, UnresolvedInterface.Reason.MISSING_SUPERTYPE))));
        }

        private static ApiSpecification payments(final String name) {
            return new ApiSpecification(name, "specs/" + name + ".yaml", List.of(new ApiOperation(name, "pay", "POST",
                "/api/payments", List.of("payment"))), null, null, null, "/api");
        }

        @Test
        @DisplayName("takes the operations from the specification, without the path of its server")
        void shouldCompleteTheClient() {
            final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
                application("payment")), List.of(ApplicationInput.analysed("order", withoutInterface()),
                    ApplicationInput.analysed("payment", payment())), Map.of("order", List.of(payments("Payment"))));

            assertThat(system.interfaceRelations()).singleElement().satisfies(relation -> {
                assertThat(relation.from()).isEqualTo(new End("order", PAYMENT_CLIENT));
                assertThat(relation.to()).isEqualTo(new End("payment", PAYMENT_API));
                assertThat(((Derived) relation.source()).matches())
                    .extracting(InterfaceRelation.OperationMatch::path).containsExactly("/payments");
            });
            assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.INTERFACE_UNRESOLVED)
                .singleElement().satisfies(finding -> assertThat(finding.message())
                    .contains("implements the missing type " + MISSING)
                    .endsWith("; its operations are taken from the specification Payment"));
        }

        @Test
        @DisplayName("takes nothing when several specifications describe the missing interface")
        void shouldReportAmbiguousSpecifications() {
            final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
                application("payment")), List.of(ApplicationInput.analysed("order", withoutInterface()),
                    ApplicationInput.analysed("payment", payment())), Map.of("order", List.of(payments("Payment"),
                        payments("Payment v2"))));

            assertThat(system.interfaceRelations()).isEmpty();
            assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.CONTRACT_AMBIGUOUS)
                .singleElement().satisfies(finding -> assertThat(finding.message())
                    .contains("several specifications (Payment, Payment v2); none is taken"));
            assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.INTERFACE_UNRESOLVED)
                .singleElement().satisfies(finding -> assertThat(finding.message()).doesNotContain("taken from"));
        }

        @Test
        @DisplayName("leaves a type alone that is no client, e.g. an inbound adapter implementing a generated interface")
        void shouldNotCompleteAnInboundAdapter() {
            final ArchitectureModel order = withoutInterface();
            final AdapterModel adapters = order.adapters();
            final ArchitectureModel inbound = new ArchitectureModel(order.types(), order.roles(), null, null, null,
                new AdapterModel(adapters.analysedTypes(), adapters.types(), adapters.inbound(), adapters.outbound(),
                    adapters.entities(), adapters.foreignKeys(), adapters.mappers(), null, null, null, List.of(
                        new UnresolvedInterface(TypeRef.of("com.example.order.web.OrderController"), MISSING,
                            UnresolvedInterface.Reason.MISSING_SUPERTYPE))));

            final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
                application("payment")), List.of(ApplicationInput.analysed("order", inbound),
                    ApplicationInput.analysed("payment", payment())), Map.of("order", List.of(payments("Payment"),
                        payments("Payment v2"))));

            assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.CONTRACT_AMBIGUOUS)
                .isEmpty();
        }

        @Test
        @DisplayName("takes the operations from a further known specification, e.g. of the catalogue")
        void shouldCompleteTheClientFromAKnownSpecification() {
            final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
                application("payment")), List.of(ApplicationInput.analysed("order", withoutInterface()),
                    ApplicationInput.analysed("payment", payment())), Map.of(), ClientSpecifications.of(List.of(
                        payments("Payment"))));

            assertThat(system.interfaceRelations()).singleElement().satisfies(relation -> assertThat(relation.to())
                .isEqualTo(new End("payment", PAYMENT_API)));
        }

        @Test
        @DisplayName("takes the specification the workspace entry consumes before those of the catalogue and all others")
        void shouldPreferTheConsumedSpecification() {
            final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
                application("payment")), List.of(ApplicationInput.analysed("order", withoutInterface()),
                    ApplicationInput.analysed("payment", payment())), Map.of(), new ClientSpecifications(Map.of(
                        "order", List.of(payments("Payment"))), Map.of("order", List.of(payments("Payment catalogue"))),
                        List.of(payments("Payment other"), payments("Payment catalogue"))));

            assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.CONTRACT_AMBIGUOUS)
                .isEmpty();
            assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.INTERFACE_UNRESOLVED)
                .singleElement().satisfies(finding -> assertThat(finding.message())
                    .endsWith("its operations are taken from the specification Payment"));
        }

        @Test
        @DisplayName("takes the specification the component in the catalogue consumes before all others")
        void shouldPreferTheSpecificationOfTheCatalogue() {
            final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
                application("payment")), List.of(ApplicationInput.analysed("order", withoutInterface()),
                    ApplicationInput.analysed("payment", payment())), Map.of(), new ClientSpecifications(null,
                        Map.of("order", List.of(payments("Payment catalogue"))), List.of(payments("Payment other"),
                            payments("Payment catalogue"))));

            assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.CONTRACT_AMBIGUOUS)
                .isEmpty();
            assertThat(system.interfaceRelations()).singleElement().satisfies(relation -> assertThat(relation.to())
                .isEqualTo(new End("payment", PAYMENT_API)));
        }

        @Test
        @DisplayName("reports the highest level with operations for the interface when it is ambiguous itself")
        void shouldReportAnAmbiguousLevel() {
            final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
                application("payment")), List.of(ApplicationInput.analysed("order", withoutInterface()),
                    ApplicationInput.analysed("payment", payment())), Map.of(), new ClientSpecifications(Map.of(
                        "order", List.of(payments("Payment"), payments("Payment v2"))), null, List.of(
                            payments("Payment"))));

            assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.CONTRACT_AMBIGUOUS)
                .singleElement().satisfies(finding -> assertThat(finding.message())
                    .contains("several specifications (Payment, Payment v2)"));
        }

        @Test
        @DisplayName("takes the specification that describes all missing interfaces of the clients of the application")
        void shouldTakeTheSpecificationOfAllMissingInterfaces() {
            final ArchitectureModel order = withoutInterface();
            final AdapterModel adapters = order.adapters();
            final ArchitectureModel twoMissing = new ArchitectureModel(order.types(), order.roles(), null, null, null,
                new AdapterModel(adapters.analysedTypes(), adapters.types(), adapters.inbound(), adapters.outbound(),
                    adapters.entities(), adapters.foreignKeys(), adapters.mappers(), null, null, null, List.of(
                        new UnresolvedInterface(PAYMENT_CLIENT, MISSING, UnresolvedInterface.Reason.MISSING_SUPERTYPE),
                        new UnresolvedInterface(PAYMENT_CLIENT, "com.example.order.client.RefundApi",
                            UnresolvedInterface.Reason.MISSING_SUPERTYPE))));
            final ApiSpecification complete = new ApiSpecification("Payment query", "specs/query.yaml", List.of(
                new ApiOperation("Payment query", "pay", "POST", "/api/payments", List.of("payment")),
                new ApiOperation("Payment query", "refund", "POST", "/api/refunds", List.of("refund"))), null, null,
                null, "/api");

            final SystemModel system = ASSEMBLER.assemble(workspace(List.of(), List.of(), application("order"),
                application("payment")), List.of(ApplicationInput.analysed("order", twoMissing),
                    ApplicationInput.analysed("payment", payment())), Map.of(), ClientSpecifications.of(List.of(
                        payments("Payment command"), complete)));

            assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.CONTRACT_AMBIGUOUS)
                .isEmpty();
            assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.INTERFACE_UNRESOLVED)
                .anySatisfy(finding -> assertThat(finding.message())
                    .endsWith("its operations are taken from the specification Payment query"));
        }
    }
}
