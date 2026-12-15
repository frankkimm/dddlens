package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.api.ApiMatch;
import de.kimmlingen.dddlens.domain.api.ApiOperation;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.frontend.FrontendApplication;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.SystemFinding.Category;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.domain.system.SystemFixtures.BANK_CLIENT;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.PAYMENT_CLIENT;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.api;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.application;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.client;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.model;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.op;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.order;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.outbound;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.payment;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.port;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.workspace;
import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Contracts of HTTP operations")
class ContractAssemblyTest {

    private static final ApiSpecification PAYMENTS = new ApiSpecification("Payment API", "specs/payment.yaml",
        List.of(new ApiOperation("Payment API", "pay", "POST", "/api/payments"),
            new ApiOperation("Payment API", "getPayment", "GET", "/api/payments/{id}")), null, null, null, "/api");

    private static final ApiSpecification ORDERS = new ApiSpecification("Orders", "specs/orders.yaml",
        List.of(new ApiOperation("Orders", "placeOrder", "POST", "/orders")));

    private static final ApiSpecification BANK = new ApiSpecification("Bank", "bank.yaml",
        List.of(new ApiOperation("Bank", "transfer", "POST", "/transfers")));

    private static final Workspace WORKSPACE = workspace(List.of(), List.of(), application("order"),
        application("payment"));

    private static final TypeRef STOCK_API = TypeRef.of("com.example.stock.api.StockApi");
    private static final TypeRef SHOP_API = TypeRef.of("com.example.shop.api.ShopApi");
    private static final TypeRef STOCK_CLIENT = TypeRef.of("com.example.shop.adapter.out.StockRestClient");
    private static final TypeRef STOCK_ADAPTER = TypeRef.of("com.example.shop.adapter.out.StockAdapter");
    private static final TypeRef STOCK_PORT = TypeRef.of("com.example.shop.application.StockPort");
    private static final TypeRef STOCK_ITEM = TypeRef.of("com.example.shop.client.StockItem");

    private static final ApiSpecification STOCK = new ApiSpecification("Stock", "specs/stock.yaml", List.of(
        new ApiOperation("Stock", "listStock", "GET", "/stock"),
        new ApiOperation("Stock", "getStockItem", "GET", "/stock/{id}")));

    private static SystemModel system(final ContractSources sources) {
        final SystemModel assembled = new SystemAssembler(List.of()).assemble(WORKSPACE, List.of(
            ApplicationInput.analysed("order", order()), ApplicationInput.analysed("payment", payment())));
        return new ContractAssembly().apply(assembled, WORKSPACE, sources);
    }

    private static ApiContract contract(final SystemModel system, final String name) {
        return system.apiContracts().stream().filter(contract -> contract.name().equals(name)).findFirst()
            .orElseThrow();
    }

    @Test
    @DisplayName("leaves a system without specifications of HTTP operations as it is")
    void shouldLeaveSystemWithoutSpecifications() {
        final SystemModel assembled = new SystemAssembler(List.of()).assemble(WORKSPACE, List.of(
            ApplicationInput.analysed("order", order()), ApplicationInput.analysed("payment", payment())));

        assertThat(new ContractAssembly().apply(assembled, WORKSPACE, null)).isSameAs(assembled);
        assertThat(new ContractAssembly().apply(assembled, WORKSPACE, new ContractSources(Map.of("order", List.of(
            new ApiSpecification("Events", "events.yaml", List.of()))), null, null))).isSameAs(assembled);
    }

    @Test
    @DisplayName("makes a specification under apis a contract of its application with the users of the code")
    void shouldMakeProvidedSpecificationContract() {
        final SystemModel system = system(new ContractSources(Map.of("payment", List.of(PAYMENTS)), null, null));

        final ApiContract contract = contract(system, "Payment API");
        assertThat(contract.origins()).containsExactly(new ContractOrigin.Workspace("payment"));
        assertThat(contract.providers()).singleElement().satisfies(provider -> {
            assertThat(provider.application()).isEqualTo("payment");
            assertThat(provider.declared()).isTrue();
            assertThat(provider.analysed()).isTrue();
            assertThat(provider.covered()).isEqualTo(1);
            assertThat(provider.operations().getFirst().stage()).isEqualTo(MatchStage.WITHOUT_SERVER_BASE);
            assertThat(provider.operations().getFirst().endpoint().method()).isEqualTo("pay");
        });
        assertThat(contract.users()).singleElement().satisfies(user -> {
            assertThat(user.participant()).isEqualTo("order");
            assertThat(user.via()).isEqualTo(new UseVia.Client(PAYMENT_CLIENT));
            assertThat(user.declared()).isFalse();
            assertThat(user.operations()).extracting(ApiOperation::id).containsExactly("pay");
        });
        assertThat(contract.deviations()).containsExactly(new ContractDeviation(
            DeviationKind.OPERATION_WITHOUT_ENDPOINT, "payment", "getPayment"));
        assertThat(system.findings()).filteredOn(finding -> finding.category()
            == Category.CONTRACT_OPERATION_WITHOUT_ENDPOINT).singleElement().satisfies(finding -> {
                assertThat(finding.severity()).isEqualTo(Severity.WARNING);
                assertThat(finding.participant()).isEqualTo("payment");
                assertThat(finding.message()).isEqualTo("payment carries out GET /api/payments/{id} of Payment API"
                    + " nowhere in its code; implement it or remove it from the specification");
            });
    }

    @Test
    @DisplayName("finds a provider by coverage and reports its endpoints without specification and the unused contract")
    void shouldFindProviderByCoverage() {
        final SystemModel system = system(new ContractSources(null, null, List.of(
            new ContractSources.CatalogSpecification("orders-api", "catalog-info.yaml", ORDERS, null))));

        final ApiContract contract = contract(system, "Orders");
        assertThat(contract.origins()).containsExactly(new ContractOrigin.Catalog("orders-api",
            "catalog-info.yaml"));
        assertThat(contract.providers()).singleElement().satisfies(provider -> {
            assertThat(provider.application()).isEqualTo("order");
            assertThat(provider.declared()).isFalse();
            assertThat(provider.operations().getFirst().stage()).isEqualTo(MatchStage.WITH_SERVER_BASE);
        });
        assertThat(contract.users()).isEmpty();
        assertThat(contract.deviations()).containsExactly(
            new ContractDeviation(DeviationKind.ENDPOINT_WITHOUT_CONTRACT, "order", "GET /orders/{id}"),
            new ContractDeviation(DeviationKind.UNUSED, "", "Orders"));
        assertThat(system.findings()).extracting(SystemFinding::category, SystemFinding::severity).contains(
            org.assertj.core.groups.Tuple.tuple(Category.ENDPOINT_WITHOUT_CONTRACT, Severity.INFO),
            org.assertj.core.groups.Tuple.tuple(Category.CONTRACT_UNUSED, Severity.INFO));
        assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.ENDPOINT_WITHOUT_CONTRACT)
            .singleElement().extracting(SystemFinding::message).isEqualTo("order offers GET /orders/{id}"
                + " (OrdersApi.getOrder), which no specification it provides describes; add it to the specification"
                + " or check whether others are meant to call it");
    }

    @Test
    @DisplayName("adds no provider by coverage to a specification whose provider is named")
    void shouldNotAddProviderByCoverageWhenNamed() {
        final SystemModel system = system(new ContractSources(Map.of("payment", List.of(ORDERS)), null, null));

        assertThat(contract(system, "Orders").providers()).extracting(ContractProvider::application)
            .containsExactly("payment");
        assertThat(contract(system(new ContractSources(null, null, List.of(new ContractSources.CatalogSpecification(
            "orders-api", "catalog-info.yaml", ORDERS, null)))), "Orders").providers())
            .extracting(ContractProvider::application).containsExactly("order");
    }

    @Test
    @DisplayName("makes no application a provider whose methods only share the names of the operations")
    void shouldNotFindProviderByOperationIdOnly() {
        final ApiSpecification reports = new ApiSpecification("Reports", "specs/reports.yaml", List.of(
            new ApiOperation("Reports", "getOrder", "GET", "/reports/{id}"),
            new ApiOperation("Reports", "listReports", "GET", "/reports")));

        final SystemModel system = system(new ContractSources(null, null, List.of(
            new ContractSources.CatalogSpecification("reports-api", "catalog-info.yaml", reports, null))));

        assertThat(contract(system, "Reports").providers()).isEmpty();
    }

    /** A system of a stock service and a shop that offers one path of it again, the shop calling the stock service. */
    private static SystemModel stockAndShop(final List<Operation> stock, final List<Operation> shop) {
        final Workspace workspace = workspace(List.of(), List.of(), application("stock"), application("shop"));
        final ArchitectureModel stockModel = model(List.of(api(STOCK_API, stock.toArray(Operation[]::new))),
            List.of(new InboundAdapterInfo(TypeRef.of("com.example.stock.adapter.in.StockController"), List.of(
                STOCK_API), null, null, null)), List.of());
        final ArchitectureModel shopModel = model(List.of(api(SHOP_API, shop.toArray(Operation[]::new))),
            List.of(new InboundAdapterInfo(TypeRef.of("com.example.shop.adapter.in.ShopController"), List.of(
                SHOP_API), null, null, null)), List.of(outbound(STOCK_ADAPTER, STOCK_PORT, client(STOCK_CLIENT,
                    STOCK_ITEM, op("listStock", "GET", "/stock", "")))),
            port(STOCK_PORT, new MethodInfo("listStock", List.of(), STOCK_ITEM, List.of())));
        final SystemModel assembled = new SystemAssembler(List.of()).assemble(workspace, List.of(
            ApplicationInput.analysed("stock", stockModel), ApplicationInput.analysed("shop", shopModel)));
        return new ContractAssembly().apply(assembled, workspace, new ContractSources(null, null, List.of(
            new ContractSources.CatalogSpecification("stock-api", "catalog-info.yaml", STOCK, null))));
    }

    @Test
    @DisplayName("makes only the application that carries out the most operations a provider of an unnamed"
        + " specification")
    void shouldTakeOnlyTheBestCoveringProvider() {
        final SystemModel system = stockAndShop(List.of(op("listStock", "GET", "/stock", ""), op("getStockItem",
            "GET", "/stock", "{id}")), List.of(op("getStockItem", "GET", "/stock", "{id}"), op("getCart", "GET",
                "/cart", "")));

        final ApiContract contract = contract(system, "Stock");
        assertThat(contract.providers()).extracting(ContractProvider::application).containsExactly("stock");
        // the shop that offers one of the paths again is a user of the contract, not a second provider
        assertThat(contract.users()).singleElement().satisfies(user -> {
            assertThat(user.participant()).isEqualTo("shop");
            assertThat(user.via()).isEqualTo(new UseVia.Client(STOCK_CLIENT));
        });
        assertThat(system.findings()).extracting(SystemFinding::category).doesNotContain(
            Category.PROVIDER_AMBIGUOUS);
        assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.ENDPOINT_WITHOUT_CONTRACT)
            .extracting(SystemFinding::participant).doesNotContain("shop");
    }

    @Test
    @DisplayName("keeps several applications that carry out the same part of an unnamed specification and reports"
        + " them")
    void shouldReportAmbiguousProviders() {
        final SystemModel system = stockAndShop(List.of(op("getStockItem", "GET", "/stock", "{id}")), List.of(
            op("getStockItem", "GET", "/stock", "{id}")));

        assertThat(contract(system, "Stock").providers()).extracting(ContractProvider::application)
            .containsExactly("shop", "stock");
        assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.PROVIDER_AMBIGUOUS)
            .singleElement().satisfies(finding -> {
                assertThat(finding.severity()).isEqualTo(Severity.WARNING);
                assertThat(finding.subject()).isEqualTo("Stock");
                assertThat(finding.message()).isEqualTo("shop, stock each carry out 1 of 2 operations of Stock;"
                    + " which of them offers it cannot be told - list the specification under apis of the"
                    + " application that offers it");
            });
        assertThat(Category.PROVIDER_AMBIGUOUS.code()).hasValue("DDDLENS-192");
    }

    @Test
    @DisplayName("keeps several applications that each carry out all operations of an unnamed specification")
    void shouldKeepProvidersThatCarryOutAllOperations() {
        final List<Operation> all = List.of(op("listStock", "GET", "/stock", ""), op("getStockItem", "GET", "/stock",
            "{id}"));

        final SystemModel system = stockAndShop(all, all);

        assertThat(contract(system, "Stock").providers()).extracting(ContractProvider::application)
            .containsExactly("shop", "stock");
        assertThat(system.findings()).extracting(SystemFinding::category).doesNotContain(
            Category.PROVIDER_AMBIGUOUS);
    }

    @Test
    @DisplayName("reports a specification no analysed application offers and checks a declared user against it")
    void shouldCheckDeclaredUserDirectly() {
        final SystemModel system = system(new ContractSources(null, Map.of("payment", List.of(BANK)), null));

        final ApiContract contract = contract(system, "Bank");
        assertThat(contract.providers()).isEmpty();
        assertThat(contract.origins()).containsExactly(new ContractOrigin.Consumed("payment"));
        assertThat(contract.users()).singleElement().satisfies(user -> {
            assertThat(user.participant()).isEqualTo("payment");
            assertThat(user.via()).isEqualTo(new UseVia.Client(BANK_CLIENT));
            assertThat(user.declared()).isTrue();
            assertThat(user.operations()).extracting(ApiOperation::id).containsExactly("transfer");
        });
        assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.CONTRACT_WITHOUT_PROVIDER)
            .singleElement().satisfies(finding -> {
                assertThat(finding.severity()).isEqualTo(Severity.INFO);
                assertThat(finding.message()).isEqualTo("Bank is offered by no analysed application; list it under"
                    + " apis of the application that offers it");
            });
        assertThat(system.findings()).extracting(SystemFinding::category).doesNotContain(Category.CONTRACT_UNUSED,
            Category.CONSUMED_CONTRACT_WITHOUT_CLIENT);
    }

    @Test
    @DisplayName("marks a user of the code the workspace names, and reports a named user without client")
    void shouldMarkDeclaredUsers() {
        final SystemModel system = system(new ContractSources(Map.of("payment", List.of(PAYMENTS)), Map.of(
            "order", List.of(PAYMENTS), "payment", List.of(ORDERS)), null));

        assertThat(contract(system, "Payment API").users()).singleElement().satisfies(user -> {
            assertThat(user.declared()).isTrue();
            assertThat(user.via()).isEqualTo(new UseVia.Client(PAYMENT_CLIENT));
        });
        assertThat(contract(system, "Payment API").origins()).containsExactly(new ContractOrigin.Consumed("order"),
            new ContractOrigin.Workspace("payment"));
        final ApiContract orders = contract(system, "Orders");
        assertThat(orders.users()).singleElement().satisfies(user -> {
            assertThat(user.participant()).isEqualTo("payment");
            assertThat(user.via()).isEqualTo(new UseVia.Declaration());
            assertThat(user.declared()).isTrue();
            assertThat(user.operations()).isEmpty();
        });
        assertThat(orders.deviations()).contains(new ContractDeviation(DeviationKind.CONSUMED_WITHOUT_CLIENT,
            "payment", ""));
        assertThat(system.findings()).filteredOn(finding -> finding.category()
            == Category.CONSUMED_CONTRACT_WITHOUT_CLIENT).singleElement().satisfies(finding -> {
                assertThat(finding.severity()).isEqualTo(Severity.WARNING);
                assertThat(finding.message()).isEqualTo("payment names Orders under consumesApis, but none of its"
                    + " clients calls an operation of it; check the client or remove the entry");
            });
        assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.CONTRACT_UNUSED)
            .isEmpty();
    }

    @Test
    @DisplayName("merges the places that name one specification and reports what reading them found")
    void shouldMergeOneSpecification() {
        final ApiSpecification broken = new ApiSpecification("Payment API", "./specs/payment.yaml", List.of(
            new ApiOperation("Payment API", "pay", "POST", "/api/payments")), null, null, List.of(
                de.kimmlingen.dddlens.domain.finding.Finding.of(
                    de.kimmlingen.dddlens.domain.finding.FindingCategory.REFERENCE_UNRESOLVED, null, "payment.yaml",
                    "#/x", "cannot be followed")));
        final SystemModel system = system(new ContractSources(Map.of("payment", List.of(PAYMENTS)), Map.of(
            "order", List.of(broken)), List.of(new ContractSources.CatalogSpecification("payment-api",
                "catalog-info.yaml", PAYMENTS, List.of("payment")))));

        assertThat(system.apiContracts()).singleElement().satisfies(contract -> {
            assertThat(contract.specification()).isEqualTo(PAYMENTS);
            assertThat(contract.origins()).extracting(ContractOrigin::type).containsExactly("catalog", "consumed",
                "workspace");
        });
        assertThat(system.findings()).extracting(SystemFinding::category).contains(Category.CONTRACT_PROBLEM);
    }

    @Test
    @DisplayName("merges by the same source in any spelling, else by the same title and version")
    void shouldMergeBySourceOrTitleAndVersion() {
        final ApiSpecification spelled = new ApiSpecification("Payment API", "./specs/../specs/payment.yaml",
            PAYMENTS.operations(), null, null, null, "/api", "1.0.0");
        final ApiSpecification second = new ApiSpecification("Payment API", "other/payment.yaml",
            PAYMENTS.operations(), null, null, null, "/api", "2.0.0");
        final SystemModel system = system(new ContractSources(Map.of("payment", List.of(PAYMENTS, second)),
            Map.of("order", List.of(spelled)), null));

        assertThat(system.apiContracts()).extracting(contract -> contract.specification().source(),
            contract -> contract.origins().size()).containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple("specs/payment.yaml", 2),
                org.assertj.core.groups.Tuple.tuple("other/payment.yaml", 1));
        assertThat(ContractAssembly.normalised("a/./b/../c.yaml")).isEqualTo("a/c.yaml");
        assertThat(ContractAssembly.normalised("..\\x\\.\\y.yaml")).isEqualTo("../x/y.yaml");
        assertThat(ContractAssembly.normalised("file:///work/a/../b.yaml")).isEqualTo("/work/b.yaml");
        assertThat(ContractAssembly.normalised("https://example.org/a/../b.yaml"))
            .isEqualTo("https://example.org/a/../b.yaml");
    }

    @Test
    @DisplayName("reports what reading a description found once, even if the channels or the catalogue name it again")
    void shouldReportReadingOnce() {
        final ApiSpecification broken = new ApiSpecification("Payment API", "./specs/payment.yaml", List.of(
            new ApiOperation("Payment API", "pay", "POST", "/api/payments")), null, null, List.of(
                de.kimmlingen.dddlens.domain.finding.Finding.of(
                    de.kimmlingen.dddlens.domain.finding.FindingCategory.REFERENCE_UNRESOLVED, null, "payment.yaml",
                    "#/x", "cannot be followed")));
        final ApiSpecification inCatalog = broken.withSource("specs/payment.yaml");
        final SystemModel assembled = new SystemAssembler(List.of()).assemble(WORKSPACE, List.of(
            ApplicationInput.analysed("order", order()), ApplicationInput.analysed("payment", payment())),
            Map.of("order", List.of(broken)));

        final SystemModel system = new ContractAssembly().apply(assembled, WORKSPACE, new ContractSources(null,
            Map.of("order", List.of(broken)), List.of(new ContractSources.CatalogSpecification("payment-api",
                "catalog-info.yaml", inCatalog, List.of("payment")))));

        assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.CONTRACT_PROBLEM)
            .hasSize(1);
    }

    @Test
    @DisplayName("says nothing about the clients of a named user whose analysis failed")
    void shouldNotJudgeAFailedUser() {
        final SystemModel assembled = new SystemAssembler(List.of()).assemble(WORKSPACE, List.of(
            ApplicationInput.analysed("order", order()), ApplicationInput.notAnalysed("payment", "no classes")));

        final SystemModel system = new ContractAssembly().apply(assembled, WORKSPACE, new ContractSources(null,
            Map.of("payment", List.of(ORDERS)), null));

        assertThat(contract(system, "Orders").users()).singleElement().satisfies(user -> assertThat(user.via())
            .isEqualTo(new UseVia.Declaration()));
        assertThat(contract(system, "Orders").deviations()).extracting(ContractDeviation::kind)
            .doesNotContain(DeviationKind.CONSUMED_WITHOUT_CLIENT);
        assertThat(system.findings()).extracting(SystemFinding::category)
            .doesNotContain(Category.CONSUMED_CONTRACT_WITHOUT_CLIENT);
    }

    @Test
    @DisplayName("lists the endpoints without contract once per application, with its first contract")
    void shouldListEndpointsWithoutContractOnce() {
        final ApiSpecification extra = new ApiSpecification("Extra", "specs/extra.yaml", List.of(
            new ApiOperation("Extra", "ping", "GET", "/ping")));
        final SystemModel system = system(new ContractSources(Map.of("order", List.of(ORDERS, extra)), null, null));

        assertThat(contract(system, "Orders").deviations()).contains(new ContractDeviation(
            DeviationKind.ENDPOINT_WITHOUT_CONTRACT, "order", "GET /orders/{id}"));
        assertThat(contract(system, "Extra").deviations()).extracting(ContractDeviation::kind)
            .doesNotContain(DeviationKind.ENDPOINT_WITHOUT_CONTRACT);
        assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.ENDPOINT_WITHOUT_CONTRACT)
            .hasSize(1);
    }

    @Test
    @DisplayName("reports a client method that fits several operations and takes it for none")
    void shouldReportAnAmbiguousClient() {
        final ApiSpecification twice = new ApiSpecification("Twice", "specs/twice.yaml", List.of(
            new ApiOperation("Twice", "pay", "POST", "/payments"), new ApiOperation("Twice", "payAgain", "POST",
                "/payments/")));
        // without the analysed provider no relation leads to the operations: the clients are checked directly
        final SystemModel assembled = new SystemAssembler(List.of()).assemble(WORKSPACE, List.of(
            ApplicationInput.analysed("order", order()), ApplicationInput.notAnalysed("payment", "no classes")));
        final SystemModel system = new ContractAssembly().apply(assembled, WORKSPACE, new ContractSources(null,
            Map.of("order", List.of(twice)), null));

        assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.CONTRACT_AMBIGUOUS)
            .singleElement().satisfies(finding -> {
                assertThat(finding.subject()).isEqualTo(PAYMENT_CLIENT.qualifiedName() + ".pay");
                assertThat(finding.message()).contains("fits several operations of Twice (pay, payAgain)");
            });
    }

    @Test
    @DisplayName("makes a frontend no user of another description whose operation only shares the identifier")
    void shouldNotTakeAFrontendCallForAnOperationOfTheSameNameElsewhere() {
        final ApiOperation list = new ApiOperation("Shop", "list", "GET", "/shop/items");
        final ApiSpecification shop = new ApiSpecification("Shop", "web/shop.yaml", List.of(list));
        final ApiSpecification stock = new ApiSpecification("Stock", "stock.yaml", List.of(
            new ApiOperation("Stock", "list", "GET", "/stock")));
        final de.kimmlingen.dddlens.domain.frontend.ApiCall call = new de.kimmlingen.dddlens.domain.frontend.ApiCall(
            "ShopService", "list", "GET", "shop/items", null, null, new de.kimmlingen.dddlens.domain.frontend
                .SourceLocation("src/app/shop.service.ts", 3), false);
        final SystemModel withFrontend = new FrontendContribution().apply(new SystemAssembler(List.of()).assemble(
            WORKSPACE, List.of(ApplicationInput.analysed("order", order()), ApplicationInput.analysed("payment",
                payment()))), List.of(new AnalysedFrontend("web", new FrontendApplication("web",
                    "typescript-angular", List.of(), List.of(), List.of(), List.of(), List.of(call), List.of()),
                    Map.of("order", List.of(shop)), new ApiMatch(List.of(), List.of(new ApiMatch.OperationTarget(
                        "order", list, null, List.of(call))), List.of()), List.of())));

        final SystemModel system = new ContractAssembly().apply(withFrontend, WORKSPACE, new ContractSources(null,
            null, List.of(new ContractSources.CatalogSpecification("stock-api", "catalog-info.yaml", stock, null))));

        assertThat(contract(system, "Shop").users()).extracting(ContractUser::participant).containsExactly("web");
        assertThat(contract(system, "Stock").users()).isEmpty();
    }

    @Test
    @DisplayName("does not repeat for a description only a frontend reads what the frontend reports already")
    void shouldNotRepeatTheFindingsOfAFrontend() {
        final ApiSpecification read = new ApiSpecification("Orders", "web/orders.yaml", List.of(
            new ApiOperation("Orders", "placeOrder", "POST", "/orders"), new ApiOperation("Orders", "cancelOrder",
                "DELETE", "/orders/{id}")));
        final SystemModel withFrontend = new FrontendContribution().apply(new SystemAssembler(List.of()).assemble(
            WORKSPACE, List.of(ApplicationInput.analysed("order", order()), ApplicationInput.analysed("payment",
                payment()))), List.of(new AnalysedFrontend("web", new FrontendApplication("web",
                    "typescript-angular", List.of(), List.of(), List.of(), List.of(), List.of(), List.of()),
                    Map.of("order", List.of(read)), new ApiMatch(List.of(), List.of(), List.of()), List.of())));

        final SystemModel system = new ContractAssembly().apply(withFrontend, WORKSPACE, null);

        assertThat(contract(system, "Orders").deviations()).contains(new ContractDeviation(
            DeviationKind.OPERATION_WITHOUT_ENDPOINT, "order", "cancelOrder"));
        assertThat(system.findings()).extracting(SystemFinding::category).doesNotContain(
            Category.CONTRACT_OPERATION_WITHOUT_ENDPOINT, Category.ENDPOINT_WITHOUT_CONTRACT);
    }
}
