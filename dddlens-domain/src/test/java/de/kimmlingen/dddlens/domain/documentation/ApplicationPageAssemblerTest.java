package de.kimmlingen.dddlens.domain.documentation;

import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.InterfaceKind;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.CodeFacts;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.Relation;
import de.kimmlingen.dddlens.domain.model.RelationKind;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.LayerShare;
import de.kimmlingen.dddlens.domain.module.ModuleDependency;
import de.kimmlingen.dddlens.domain.module.ModuleFacts;
import de.kimmlingen.dddlens.domain.module.ModuleInfo;
import de.kimmlingen.dddlens.domain.module.ModuleLayer;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import de.kimmlingen.dddlens.domain.usecase.AccessKind;
import de.kimmlingen.dddlens.domain.usecase.Endpoint;
import de.kimmlingen.dddlens.domain.usecase.EndpointKind;
import de.kimmlingen.dddlens.domain.usecase.EntryKind;
import de.kimmlingen.dddlens.domain.usecase.EntryPoint;
import de.kimmlingen.dddlens.domain.usecase.Participant;
import de.kimmlingen.dddlens.domain.usecase.Reach;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import de.kimmlingen.dddlens.domain.usecase.ViewLayer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("ApplicationPageAssembler")
class ApplicationPageAssemblerTest {

    private static final RoleSource SOURCE = RoleSource.of(RoleSourceKind.YAML_CLASS, "classes");
    private static final TypeRef VOID = TypeRef.of("void");
    private static final TypeRef ORDER = type("domain.Order");
    private static final TypeRef ORDER_ID = type("domain.OrderId");
    private static final TypeRef LINE = type("domain.OrderLine");
    private static final TypeRef MONEY = type("domain.Money");
    private static final TypeRef PRICING = type("domain.Pricing");
    private static final TypeRef PLACED = type("domain.OrderPlaced");
    private static final TypeRef PLACE = type("application.PlaceOrderUseCase");
    private static final TypeRef COMMAND = type("application.PlaceOrderCommand");
    private static final TypeRef HANDLER = type("application.PlaceOrderHandler");
    private static final TypeRef ORDERS = type("application.OrderRepository");
    private static final TypeRef PAYMENTS = type("application.PaymentPort");
    private static final TypeRef CLOCK = type("application.ClockPort");
    private static final TypeRef CONTROLLER = type("adapter.in.OrderResource");
    private static final TypeRef API = type("api.OrdersApi");
    private static final TypeRef JPA_ADAPTER = type("adapter.out.OrderJpaAdapter");
    private static final TypeRef ENTITY = type("adapter.out.OrderEntity");
    private static final TypeRef PAYMENT_ADAPTER = type("adapter.out.PaymentClientAdapter");
    private static final TypeRef PAYMENT_CLIENT = type("adapter.out.PaymentClient");

    private final ApplicationPageAssembler assembler = new ApplicationPageAssembler();

    @Nested
    @DisplayName("overview")
    class Overview {

        @Test
        @DisplayName("names the source and the key figures of the model")
        void shouldNameKeyFigures() {
            final Section overview = section(page(input()), SectionId.OVERVIEW);

            assertThat(((Block.Paragraph) overview.blocks().get(0)).text().arguments())
                .containsExactly("order-service 1.0.0 (5f3e9a1)", "0.1.0");
            assertThat(table(overview, 0).rows()).extracting(row -> row.get(1).text().literal())
                .containsExactly("1", "1", "1 / 3", "1 / 2", "14 / 12", "0 / 1 / 0");
        }

        @Test
        @DisplayName("names files, lines and the largest classes when the sources were read")
        void shouldNameTheFiguresOfTheCode() {
            final ApplicationPageInput plain = input();
            final ApplicationPageInput withCode = new ApplicationPageInput(plain.model().withCode(
                new CodeFacts(12, 840, List.of(
                    new CodeFacts.SourceFile("com.example.order.Order", 120),
                    new CodeFacts.SourceFile("com.example.order.Line", 40)))),
                plain.header(), plain.basePackage(), plain.diagrams(), plain.useCaseViews(), plain.unused(),
                plain.sections(), plain.handovers());

            final Block.Table figures = table(section(page(withCode), SectionId.OVERVIEW), 0);

            assertThat(figures.rows()).extracting(row -> row.get(0).text().key(), row -> row.get(1).text().literal())
                .endsWith(tuple(TextKey.METRIC_FILES, "12"), tuple(TextKey.METRIC_LINES, "840"),
                    tuple(TextKey.METRIC_LARGEST, "Order (120), Line (40)"));
        }

        @Test
        @DisplayName("links the overview page of the system first, when one was written")
        void shouldLinkTheSystemOverview() {
            final Block.Table figures = table(section(page(input().withSystemPage("index")), SectionId.OVERVIEW),
                0);

            assertThat(figures.rows().get(0)).extracting(cell -> cell.text().key(), Cell::link)
                .containsExactly(tuple(TextKey.METRIC_SYSTEM, null),
                    tuple(TextKey.SYSTEM_OVERVIEW_LINK, "page:index"));
        }

        @Test
        @DisplayName("names no system without an overview page of it")
        void shouldNameNoSystemWithoutOverview() {
            final Block.Table figures = table(section(page(input()), SectionId.OVERVIEW), 0);

            assertThat(figures.rows()).extracting(row -> row.get(0).text().key())
                .doesNotContain(TextKey.METRIC_SYSTEM);
        }
    }

    @Nested
    @DisplayName("domain")
    class Domain {

        @Test
        @DisplayName("lists each aggregate with identity, entities, values and repository, then services and events")
        void shouldListAggregates() {
            final Section domain = section(page(input()), SectionId.DOMAIN);

            assertThat(cells(table(domain, 0).rows().get(0))).containsExactly("domain.Order", "domain.OrderId",
                "domain.OrderLine", "domain.Money", "application.OrderRepository");
            assertThat(table(domain, 0).rows().get(0).get(0).link()).isEqualTo("#aggregate-order");
            assertThat(cells(table(domain, 1).rows().get(0))).containsExactly("domain.Pricing", "Domain service");
            assertThat(cells(table(domain, 2).rows().get(0))).containsExactly("domain.OrderPlaced", "Domain event");
            assertThat(domain.subsections()).extracting(Section::anchor).containsExactly("aggregate-order");
            assertThat(domain.subsections().get(0).blocks().get(0)).isEqualTo(new Block.DiagramRef(
                "DOMAIN_AGGREGATE:aggregate-Order", Text.of(TextKey.CAPTION_AGGREGATE, "Order")));
        }

        @Test
        @DisplayName("shows the application models when there are no aggregates")
        void shouldShowApplicationModelsWithoutAggregates() {
            final TypeRef model = type("application.Report");
            final ArchitectureModel withoutAggregates = new ArchitectureModel(new TreeMap<>(Map.of(model,
                TypeInfo.of(model, TypeKind.RECORD))), new TreeMap<>(Map.of(model, ddd(model,
                    Role.APPLICATION_MODEL))), null, null, null);
            final Section domain = section(page(new ApplicationPageInput(withoutAggregates, header(), "com.example",
                List.of(new DiagramSpec("overview", DiagramKind.DOMAIN_OVERVIEW, "Overview", List.of())), null, null,
                null)), SectionId.DOMAIN);

            assertThat(domain.blocks().get(0)).isInstanceOf(Block.DiagramRef.class);
            assertThat(cells(table(domain, 0).rows().get(0))).containsExactly("application.Report", "record");
        }
    }

    @Nested
    @DisplayName("use cases")
    class UseCases {

        @Test
        @DisplayName("take input, kind, implementation, ports and endpoints from the views, with their pictures")
        void shouldTakeTheViews() {
            final Section useCases = section(page(input()), SectionId.USE_CASES);

            assertThat(cells(table(useCases, 0).rows().get(0))).containsExactly("application.PlaceOrderUseCase",
                "application.PlaceOrderCommand", "", "application.PlaceOrderHandler",
                "application.OrderRepository, application.PaymentPort", "orders (W), PaymentClient", "");
            assertThat(table(useCases, 0).rows().get(0).get(2).text().key()).isEqualTo(TextKey.KIND_WRITING);
            assertThat(table(useCases, 0).rows().get(0).get(6).link()).isEqualTo("diagram:SEQUENCE:sequence-Place");
            assertThat(useCases.subsections()).extracting(Section::anchor).containsExactly("use-case-placeorderusecase");
        }

        @Test
        @DisplayName("list the handovers of the paths to the channels, the use cases linked to their pictures")
        void shouldListHandoverPaths() {
            final ApplicationPageInput full = input();
            final de.kimmlingen.dddlens.domain.usecase.EntryPoint writer = full.useCaseViews().get(0).entry();
            final de.kimmlingen.dddlens.domain.usecase.EntryPoint sender = new de.kimmlingen.dddlens.domain.usecase
                .EntryPoint(EntryKind.USE_CASE, type("application.SendEventsUseCase"), null, List.of());
            final Section useCases = section(page(new ApplicationPageInput(full.model(), full.header(),
                full.basePackage(), full.diagrams(), full.useCaseViews(), null, null, List.of(
                    new de.kimmlingen.dddlens.domain.usecase.HandoverDerivation.HandoverPath("orders.placed", sender,
                        List.of(new de.kimmlingen.dddlens.domain.usecase.HandoverDerivation.Handover("outbox", writer,
                            sender)), List.of(writer))))), SectionId.USE_CASES);

            assertThat(useCases.subsections()).extracting(Section::anchor)
                .containsExactly("handovers", "use-case-placeorderusecase");
            final List<Block> blocks = useCases.subsections().get(0).blocks();
            assertThat(blocks.get(0)).isEqualTo(new Block.Paragraph(Text.of(TextKey.HANDOVERS_INTRO)));
            final Block.Steps path = (Block.Steps) blocks.get(1);
            assertThat(path.title()).isEqualTo(Text.of(TextKey.HANDOVER_PATH, "orders.placed"));
            assertThat(path.steps().get(0).get(0).text().key()).isEqualTo(TextKey.HANDOVER_TRIGGERS);
            assertThat(path.steps().get(0).get(1).link()).isEqualTo("#use-case-placeorderusecase");
            assertThat(cells(path.steps().get(1))).containsExactly("application.PlaceOrderUseCase", " → ", "outbox",
                " → ", "application.SendEventsUseCase");
            assertThat(cells(path.steps().get(2))).containsExactly("application.SendEventsUseCase", " → ",
                "orders.placed");
        }

        @Test
        @DisplayName("without views list the use cases of the model without endpoints and pictures")
        void shouldListUseCasesWithoutViews() {
            final ApplicationPageInput full = input();
            final Section useCases = section(page(new ApplicationPageInput(full.model(), full.header(),
                full.basePackage(), full.diagrams(), null, null, null)), SectionId.USE_CASES);

            assertThat(cells(table(useCases, 0).rows().get(0))).startsWith("application.PlaceOrderUseCase",
                "application.PlaceOrderCommand", "", "application.PlaceOrderHandler", "", "");
            assertThat(useCases.subsections()).isEmpty();
        }
    }

    @Nested
    @DisplayName("ports and adapters")
    class PortsAndAdapters {

        @Test
        @DisplayName("name inbound and outbound adapters with interface and target, and ports without adapter")
        void shouldNameAdapters() {
            final Section ports = section(page(input()), SectionId.PORTS_AND_ADAPTERS);
            final Section inbound = ports.subsections().get(0);
            final Section outbound = ports.subsections().get(1);

            assertThat(cells(table(inbound, 0).rows().get(0))).containsExactly("application.PlaceOrderUseCase",
                "adapter.in.OrderResource", "api.OrdersApi");
            assertThat(table(outbound, 0).rows()).hasSize(3);
            assertThat(cells(table(outbound, 0).rows().get(0))).containsExactly("application.ClockPort",
                "Secondary port", "", "");
            assertThat(table(outbound, 0).rows().get(0).get(2).text().key()).isEqualTo(TextKey.NO_ADAPTER_FOUND);
            assertThat(table(outbound, 0).rows().get(1).get(3).text()).isEqualTo(Text.of(TextKey.TABLES, "orders"));
            assertThat(cells(table(outbound, 0).rows().get(2))).endsWith("payment");
        }

        @Test
        @DisplayName("embeds the diagram of each single adapter in a subsection of its own, as for the aggregates")
        void shouldListDetailDiagrams() {
            final ApplicationPageInput plain = input();
            final List<DiagramSpec> diagrams = new ArrayList<>(plain.diagrams());
            diagrams.add(new DiagramSpec("adapter-in-overview", DiagramKind.ADAPTER_IN_OVERVIEW, "Inbound adapters",
                List.of()));
            diagrams.add(new DiagramSpec("adapter-in-OrderResource", DiagramKind.ADAPTER_IN_DETAIL, "OrderResource",
                List.of(CONTROLLER)));
            diagrams.add(new DiagramSpec("adapter-out-PaymentClientAdapter", DiagramKind.ADAPTER_OUT_DETAIL,
                "PaymentClientAdapter", List.of(PAYMENT_ADAPTER)));
            diagrams.add(new DiagramSpec("adapter-out-OrderJpaAdapter", DiagramKind.ADAPTER_OUT_DETAIL,
                "OrderJpaAdapter", List.of(JPA_ADAPTER)));
            final Section ports = section(page(new ApplicationPageInput(plain.model(), plain.header(),
                plain.basePackage(), diagrams, plain.useCaseViews(), plain.unused(), plain.sections(),
                plain.handovers(), plain.systemPage())), SectionId.PORTS_AND_ADAPTERS);
            final Section inbound = ports.subsections().get(0);
            final Section outbound = ports.subsections().get(1);

            assertThat(inbound.blocks().get(0)).isInstanceOf(Block.DiagramRef.class);
            assertThat(inbound.subsections()).singleElement().satisfies(detail -> {
                assertThat(detail.anchor()).isEqualTo("adapter-in-orderresource");
                assertThat(detail.title()).isEqualTo(Text.of(TextKey.SUB_ADAPTER, "OrderResource"));
                assertThat(detail.blocks()).containsExactly(new Block.DiagramRef(
                    "ADAPTER_IN_DETAIL:adapter-in-OrderResource", Text.of(TextKey.CAPTION_ADAPTER, "OrderResource")));
            });
            assertThat(outbound.subsections()).flatExtracting(Section::blocks).containsExactly(
                new Block.DiagramRef("ADAPTER_OUT_DETAIL:adapter-out-OrderJpaAdapter",
                    Text.of(TextKey.CAPTION_ADAPTER, "OrderJpaAdapter")),
                new Block.DiagramRef("ADAPTER_OUT_DETAIL:adapter-out-PaymentClientAdapter",
                    Text.of(TextKey.CAPTION_ADAPTER, "PaymentClientAdapter")));
        }

        @Test
        @DisplayName("adds no subsections of single adapters without their diagrams")
        void shouldOmitDetailsWithoutDiagrams() {
            final Section ports = section(page(input()), SectionId.PORTS_AND_ADAPTERS);

            assertThat(ports.subsections()).flatExtracting(Section::subsections).isEmpty();
        }
    }

    @Nested
    @DisplayName("interfaces")
    class Interfaces {

        @Test
        @DisplayName("list offered operations, used clients, channels and interfaces without a known consumer")
        void shouldListInterfaces() {
            final Section interfaces = section(page(input()), SectionId.INTERFACES);

            assertThat(interfaces.subsections()).extracting(Section::anchor).containsExactly("interface-ordersapi",
                "used", "channels", "without-consumer");
            assertThat(cells(table(interfaces.subsections().get(0), 0).rows().get(0))).containsExactly("placeOrder",
                "POST", "/orders");
            assertThat(cells(table(interfaces.subsections().get(1), 0).rows().get(0))).containsExactly(
                "adapter.out.PaymentClient", "adapter.out.PaymentClientAdapter", "payment");
            assertThat(cells(table(interfaces.subsections().get(2), 0).rows().get(0))).containsExactly(
                "orders.placed", "jms", "", "adapter.out.PaymentClientAdapter");
            assertThat(cells(table(interfaces.subsections().get(3), 0).rows().get(0))).containsExactly(
                "api.OrdersQueryApi", "");
        }

        @Test
        @DisplayName("leave out the consumers outside of a workspace")
        void shouldLeaveOutConsumersOutsideAWorkspace() {
            final ApplicationPageInput full = input();
            final Section interfaces = section(page(new ApplicationPageInput(full.model(), full.header(),
                full.basePackage(), full.diagrams(), full.useCaseViews(), null, null)), SectionId.INTERFACES);

            assertThat(interfaces.subsections()).extracting(Section::anchor).doesNotContain("without-consumer");
        }
    }

    @Nested
    @DisplayName("persistence and findings")
    class PersistenceAndFindings {

        @Test
        @DisplayName("link each table through its adapter to the aggregate, and list the findings")
        void shouldLinkTablesAndListFindings() {
            final Page page = page(input());

            assertThat(cells(table(section(page, SectionId.PERSISTENCE), 0).rows().get(0))).containsExactly(
                "orders", "adapter.out.OrderEntity", "domain.Order");
            final List<Cell> finding = table(section(page, SectionId.FINDINGS), 0).rows().get(0);
            assertThat(finding.get(0).text().key()).isEqualTo(TextKey.SEVERITY_WARNING);
            assertThat(finding.get(1).text().literal()).isEqualTo("DDDLENS-103");
        }

        @Test
        @DisplayName("names a database whose tables are unknown")
        void shouldNameDatabaseWithoutTables() {
            final AdapterModel adapters = new AdapterModel(new TreeSet<>(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), null, null, new DatabaseUse(new TreeSet<>(Set.of(new DatabaseUse.Access("JPA", "JPA", 10))),
                    List.of(JPA_ADAPTER)));
            final ArchitectureModel model = new ArchitectureModel(new TreeMap<>(), new TreeMap<>(), null, null, null,
                adapters);

            final Section persistence = section(page(new ApplicationPageInput(model, header(), null, null, null, null,
                null)), SectionId.PERSISTENCE);

            assertThat(persistence.blocks().get(0)).isEqualTo(new Block.Notice(Text.of(
                TextKey.DATABASE_TABLES_UNKNOWN, "jpa")));
        }
    }

    @Test
    @DisplayName("shows the Maven modules with diagram, table and the findings on the direction")
    void shouldShowTheModules() {
        final ApplicationPageInput full = input();
        final ModuleFacts facts = new ModuleFacts(List.of(
            new ModuleInfo("shop-domain", "com.example:shop-domain", true, null, ModuleLayer.DOMAIN, false, List.of(
                new LayerShare(ModuleLayer.DOMAIN, 4, 100))),
            new ModuleInfo("shop-boot", "com.example:shop-boot", true, null, ModuleLayer.CONFIGURATION, true, null),
            new ModuleInfo("shop-api", "com.example:shop-api", false, null, null, false, null)),
            List.of(new ModuleDependency("shop-domain", "shop-boot", "compile", ModuleDependency.Assessment.OUTWARD),
                new ModuleDependency("shop-domain", "shop-api", "compile", null)), null, null);
        final ArchitectureModel model = full.model().withModules(facts).withFindings(List.of(Finding.of(
            FindingCategory.MODULE_DEPENDENCY_OUTWARD, null, "shop-domain", "shop-boot")));
        final List<DiagramSpec> diagrams = new ArrayList<>(full.diagrams());
        diagrams.add(new DiagramSpec("modules", DiagramKind.MODULES, "Modules", List.of()));

        final Section modules = section(page(new ApplicationPageInput(model, full.header(), full.basePackage(),
            diagrams, full.useCaseViews(), full.unused(), null)), SectionId.MODULES);

        assertThat(modules.blocks().get(0)).isEqualTo(new Block.DiagramRef("MODULES:modules",
            Text.of(TextKey.CAPTION_MODULES)));
        assertThat(table(modules, 0).rows()).extracting(ApplicationPageAssemblerTest::cells).containsExactly(
            List.of("shop-api", "", "", "", ""),
            List.of("shop-boot", "", "", "0", ""),
            List.of("shop-domain", "", "", "4", "shop-api, shop-boot"));
        assertThat(table(modules, 0).rows().get(1).get(1).text().key()).isEqualTo(TextKey.MODULE_LAYER_CONFIGURATION);
        assertThat(table(modules, 0).rows().get(2).get(1).text().key()).isEqualTo(TextKey.MODULE_LAYER_DOMAIN);
        assertThat(table(modules, 0).rows().get(1).get(2).text().key()).isEqualTo(TextKey.LAYER_CONFIGURED);
        assertThat(table(modules, 0).rows().get(0).get(1).text().key()).isEqualTo(TextKey.MODULE_NOT_ANALYSED);
        assertThat(table(modules, 1).rows()).extracting(ApplicationPageAssemblerTest::cells).containsExactly(
            List.of("DDDLENS-126", "Module shop-domain depends on shop-boot (outward)."));
        assertThat(page(full).contents()).doesNotContain(SectionId.MODULES);
    }

    @Test
    @DisplayName("leaves out empty and unselected sections and keeps the fixed order")
    void shouldLeaveOutEmptyAndUnselectedSections() {
        final ApplicationPageInput full = input();
        final Page selected = page(new ApplicationPageInput(full.model(), full.header(), full.basePackage(),
            full.diagrams(), full.useCaseViews(), full.unused(), EnumSet.of(SectionId.FINDINGS, SectionId.DOMAIN)));
        final Page empty = page(new ApplicationPageInput(new ArchitectureModel(new TreeMap<>(), new TreeMap<>(), null,
            null, null), header(), null, null, null, null, null));

        assertThat(selected.contents()).containsExactly(SectionId.DOMAIN, SectionId.FINDINGS);
        assertThat(page(full).contents()).containsExactly(SectionId.OVERVIEW, SectionId.DOMAIN, SectionId.USE_CASES,
            SectionId.PORTS_AND_ADAPTERS, SectionId.INTERFACES, SectionId.PERSISTENCE, SectionId.FINDINGS);
        assertThat(empty.contents()).containsExactly(SectionId.OVERVIEW);
        assertThat(empty.id()).isEqualTo("order-service");
        assertThat(ApplicationPageAssembler.pageId("Order Service/1")).isEqualTo("Order-Service-1");
        assertThat(ApplicationPageAssembler.pageId("//")).isEqualTo("-");
    }

    private Page page(final ApplicationPageInput input) {
        return assembler.assemble(input);
    }

    private static Section section(final Page page, final SectionId id) {
        return page.sections().stream().filter(section -> section.id() == id).findFirst().orElseThrow();
    }

    private static Block.Table table(final Section section, final int index) {
        return (Block.Table) section.blocks().stream().filter(Block.Table.class::isInstance).toList().get(index);
    }

    private static List<String> cells(final List<Cell> row) {
        return row.stream().map(cell -> cell.text().literal() == null ? "" : cell.text().literal()).toList();
    }

    private static PageHeader header() {
        return new PageHeader("order-service", "1.0.0", "5f3e9a1", "0.1.0");
    }

    private static ApplicationPageInput input() {
        final TreeMap<TypeRef, TypeInfo> types = new TreeMap<>();
        for (final TypeRef type : List.of(ORDER, ORDER_ID, LINE, MONEY, PRICING, PLACED, COMMAND, CLOCK, PAYMENTS,
                ORDERS)) {
            types.put(type, TypeInfo.of(type, type == CLOCK || type == PAYMENTS || type == ORDERS ? TypeKind.INTERFACE
                : TypeKind.CLASS));
        }
        types.put(PLACE, new TypeInfo(PLACE, TypeKind.INTERFACE, null, null, null, List.of(new MethodInfo("execute",
            List.of(COMMAND), VOID, List.of())), null, null));
        types.put(HANDLER, new TypeInfo(HANDLER, TypeKind.CLASS, new TreeSet<>(Set.of(PLACE)), null, null,
            List.of(new MethodInfo("execute", List.of(COMMAND), VOID, List.of())), null, null));
        types.put(type("application.Helper"), TypeInfo.of(type("application.Helper"), TypeKind.CLASS));
        types.put(type("application.Other"), TypeInfo.of(type("application.Other"), TypeKind.CLASS));
        final TreeMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        roles.put(ORDER, ddd(ORDER, Role.AGGREGATE_ROOT));
        roles.put(ORDER_ID, ddd(ORDER_ID, Role.IDENTITY));
        roles.put(LINE, ddd(LINE, Role.ENTITY));
        roles.put(MONEY, ddd(MONEY, Role.VALUE_OBJECT));
        roles.put(PRICING, ddd(PRICING, Role.DOMAIN_SERVICE));
        roles.put(PLACED, ddd(PLACED, Role.DOMAIN_EVENT));
        roles.put(COMMAND, ddd(COMMAND, Role.DOMAIN_COMMAND));
        roles.put(PLACE, new ResolvedRoles(role(PLACE, Role.APPLICATION_SERVICE, RoleDetails.none()),
            role(PLACE, Role.PRIMARY_PORT, RoleDetails.none())));
        roles.put(HANDLER, ddd(HANDLER, Role.APPLICATION_SERVICE));
        roles.put(ORDERS, new ResolvedRoles(role(ORDERS, Role.REPOSITORY, new RoleDetails(null, null, null, ORDER,
            null, false, null, null, null, null)), null));
        roles.put(PAYMENTS, new ResolvedRoles(null, role(PAYMENTS, Role.SECONDARY_PORT, RoleDetails.none())));
        roles.put(CLOCK, new ResolvedRoles(null, role(CLOCK, Role.SECONDARY_PORT, RoleDetails.none())));
        final TreeSet<Relation> relations = new TreeSet<>(List.of(
            new Relation(ORDER, ORDER_ID, RelationKind.IDENTIFIED_BY, null, null),
            new Relation(ORDER, LINE, RelationKind.CONTAINS, null, null),
            new Relation(LINE, MONEY, RelationKind.CONTAINS, null, null)));
        final TreeSet<Finding> findings = new TreeSet<>(List.of(Finding.of(FindingCategory.UNASSIGNED_IN_SCOPE,
            type("application.Helper"))));
        final InboundAdapterInfo resource = new InboundAdapterInfo(CONTROLLER, List.of(API), List.of(
            new InboundAdapterInfo.ServiceCall(PLACE, List.of())), null, null, null, List.of(new Operation(
                "placeOrder", "void", List.of(), new HttpEndpoint("POST", "/orders", null, false))), InterfaceKind.REST,
            null);
        final OutboundAdapterInfo jpa = new OutboundAdapterInfo(JPA_ADAPTER, false, List.of(ORDERS), List.of(),
            List.of(ENTITY));
        final OutboundAdapterInfo payment = new OutboundAdapterInfo(PAYMENT_ADAPTER, false, List.of(PAYMENTS),
            List.of(new OutboundAdapterInfo.ClientUse(PAYMENT_CLIENT, List.of(), List.of(), "payment", null, null)),
            List.of());
        final AdapterModel adapters = new AdapterModel(new TreeSet<>(), List.of(), List.of(resource),
            List.of(jpa, payment), List.of(new PersistenceEntity(ENTITY, "OrderEntity", "orders", true, List.of(),
                List.of())), List.of(), List.of(), null, List.of(new MessageChannel("orders.placed",
                    new MessageChannel.Technology("JMS"), MessageChannel.Flow.OUT, PAYMENT_ADAPTER, "send")), null);
        final ArchitectureModel model = new ArchitectureModel(types, roles, relations, findings, null, adapters);
        final UseCaseView view = new UseCaseView(new EntryPoint(EntryKind.USE_CASE, PLACE, null, List.of("placeOrder")),
            COMMAND, AccessKind.WRITE, List.of(new Participant(HANDLER, ViewLayer.APPLICATION, null, Reach.DIRECT),
                new Participant(ORDERS, ViewLayer.OUTBOUND_PORT, null, Reach.DIRECT),
                new Participant(PAYMENTS, ViewLayer.OUTBOUND_PORT, null, Reach.DIRECT)), null, null,
            List.of(new Endpoint(EndpointKind.TABLE, "orders", null, AccessKind.WRITE),
                new Endpoint(EndpointKind.EXTERNAL_SYSTEM, "PaymentClient", "payment", null)), null, null);
        final List<DiagramSpec> diagrams = new ArrayList<>(List.of(
            new DiagramSpec("aggregate-Order", DiagramKind.DOMAIN_AGGREGATE, "Order", List.of(ORDER)),
            new DiagramSpec("use-case-PlaceOrderUseCase", DiagramKind.USE_CASE, "Place", List.of(PLACE)),
            new DiagramSpec("sequence-Place", DiagramKind.SEQUENCE, "Place", List.of(PLACE))));
        return new ApplicationPageInput(model, header(), "com.example", diagrams, List.of(view),
            List.of(new UnusedInterface("order-service", "com.example.api.OrdersQueryApi",
                UnusedInterface.Certainty.UNUSED)), null);
    }

    private static TypeRef type(final String name) {
        return TypeRef.of("com.example." + name);
    }

    private static ResolvedRoles ddd(final TypeRef type, final Role role) {
        return new ResolvedRoles(role(type, role, RoleDetails.none()), null);
    }

    private static ResolvedRole role(final TypeRef type, final Role role, final RoleDetails details) {
        return new ResolvedRole(new RoleAssignment(type, role, details, SOURCE), null);
    }

    @SuppressWarnings("unused")
    private static Optional<Section> none() {
        return Optional.empty();
    }
}
