package de.kimmlingen.dddlens.domain.documentation;

import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.domain.deployment.Delivery;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.Environment;
import de.kimmlingen.dddlens.domain.deployment.ImageRef;
import de.kimmlingen.dddlens.domain.deployment.MeshCheck;
import de.kimmlingen.dddlens.domain.deployment.Resource;
import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ChannelRelation;
import de.kimmlingen.dddlens.domain.system.ExternalSystem;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation;
import de.kimmlingen.dddlens.domain.system.MemberRef;
import de.kimmlingen.dddlens.domain.system.ProcessLink;
import de.kimmlingen.dddlens.domain.system.SystemColor;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import de.kimmlingen.dddlens.domain.system.SystemGroups;
import de.kimmlingen.dddlens.domain.system.SystemMembership;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemParticipant;
import de.kimmlingen.dddlens.domain.system.SystemStatus;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SystemPageAssembler")
class SystemPageAssemblerTest {

    private static final PageHeader HEADER = new PageHeader("shop", null, null, "0.1.0");

    private final SystemPageAssembler assembler = new SystemPageAssembler();

    @Test
    @DisplayName("shows context, systems, relations, applications with their state, unused interfaces and findings")
    void shouldShowAllSections() {
        final Page page = assembler.assemble(input(List.of(new SystemPageInput.ApplicationEntry("orders", "1.0",
            "orders", null), new SystemPageInput.ApplicationEntry("billing", "2.0", "billing", "build failed"))));

        assertThat(page.id()).isEqualTo("index");
        assertThat(page.title()).isEqualTo(Text.of(TextKey.PAGE_SYSTEM, "shop"));
        assertThat(page.contents()).containsExactly(SectionId.CONTEXT, SectionId.SYSTEMS, SectionId.RELATIONS,
            SectionId.APPLICATIONS, SectionId.UNUSED_INTERFACES, SectionId.SYSTEM_FINDINGS);
        assertThat(section(page, SectionId.CONTEXT).blocks()).hasSize(2);
        final List<Cell> bank = table(page, SectionId.SYSTEMS).rows().get(0);
        assertThat(bank.get(0).text().literal()).isEqualTo("bank");
        assertThat(bank.get(3).text().key()).isEqualTo(TextKey.STATE_PLANNED);
        final List<List<Cell>> relations = table(page, SectionId.RELATIONS).rows();
        assertThat(relations).hasSize(2);
        assertThat(relations.get(1).get(2).text().literal()).isEqualTo("orders.placed");
        assertThat(relations.get(0).get(5).text().key()).isEqualTo(TextKey.ORIGIN_DECLARED);
        final List<List<Cell>> applications = table(page, SectionId.APPLICATIONS).rows();
        assertThat(applications.get(0).get(0).link()).isEqualTo("page:billing");
        assertThat(applications.get(0).get(2).text()).isEqualTo(Text.of(TextKey.STATE_FAILED, "build failed"));
        assertThat(applications.get(1).get(2).text().key()).isEqualTo(TextKey.STATE_DOCUMENTED);
        assertThat(table(page, SectionId.UNUSED_INTERFACES).rows().get(0).get(2).text().key())
            .isEqualTo(TextKey.CONSUMER_UNDETERMINED);
        assertThat(table(page, SectionId.SYSTEM_FINDINGS).rows().get(0).get(1).text().literal())
            .isEqualTo("interface-without-consumer");
    }

    @Test
    @DisplayName("shows the diagrams of the contract channels and links a contract channel of a relation to its diagram")
    void shouldShowContractChannels() {
        final SystemModel base = model();
        final SystemModel model = new SystemModel(base.participants(), base.interfaceRelations(), null,
            base.findings(), null, List.of(new ChannelRelation("orders", "billing", "orderEvents",
                new MessageChannel.Technology("JMS"), "Shop events#orderEvents", null,
                ChannelRelation.Basis.CONTRACT)));
        final Page page = assembler.assemble(new SystemPageInput("index", HEADER, model, List.of(), null, null, null,
            null, Map.of("Shop events#orderEvents", "SYSTEM:contract-channel-shop-events-orderevents")));

        assertThat(section(page, SectionId.CONTEXT).blocks()).singleElement().isEqualTo(new Block.DiagramRef(
            "SYSTEM:contract-channel-shop-events-orderevents", Text.of(TextKey.CAPTION_CONTRACT_CHANNEL,
                "orderEvents")));
        final Cell contract = table(page, SectionId.RELATIONS).rows().get(1).get(3);
        assertThat(contract.text().literal()).as("without a described channel its name").isEqualTo("orderEvents");
        assertThat(contract.link()).isEqualTo("diagram:SYSTEM:contract-channel-shop-events-orderevents");
        assertThat(de.kimmlingen.dddlens.domain.system.SystemContracts.diagramName("Shop events", "orderEvents"))
            .isEqualTo("contract-channel-shop-events-orderevents");
    }

    @Test
    @DisplayName("shows the process map with the applications taking part, the processes started and the messages")
    void shouldShowTheProcessMap() {
        final SystemModel model = model().withProcessLinks(List.of(new ProcessLink("orders", "order", "Order", true,
            List.of("payments"), List.of("bank"), List.of(new ProcessLink.Call("pay", "payment", "payments",
                "payment"), new ProcessLink.Call("lost", "archive", null, null)), List.of(new ProcessLink.Message(
                    "order.done", "shipping", "shipping", ProcessLink.Basis.MODEL))), new ProcessLink("payments",
                        "payment", null, false, null, null, null, null)));

        final Page page = assembler.assemble(new SystemPageInput("index", HEADER, model, List.of(
            new SystemPageInput.ApplicationEntry("orders", "1.0", "orders/index", null)), null, null, null, null,
            null, "SYSTEM:system-process-map"));

        assertThat(section(page, SectionId.PROCESS_MAP).blocks().getFirst()).isEqualTo(new Block.DiagramRef(
            "SYSTEM:system-process-map", Text.of(TextKey.CAPTION_PROCESS_MAP)));
        final List<List<Cell>> rows = ((Block.Table) section(page, SectionId.PROCESS_MAP).blocks().get(1)).rows();
        assertThat(rows.getFirst()).extracting(cell -> cell.text().literal()).containsExactly("orders",
            "Order (order)", "payments", "bank", "payments / payment, archive", "order.done → shipping / shipping", "");
        assertThat(rows.getFirst().getFirst().link()).isEqualTo("page:orders/index");
        assertThat(rows.get(1).get(1).text().literal()).isEqualTo("payment");
        assertThat(assembler.assemble(new SystemPageInput("index", HEADER, model(), List.of(), null, null, null,
            null, null, null)).contents()).doesNotContain(SectionId.PROCESS_MAP);
    }

    @Test
    @DisplayName("leaves out empty and unselected sections")
    void shouldLeaveOutEmptySections() {
        final Page empty = assembler.assemble(new SystemPageInput("index", HEADER, new SystemModel(null, null, null,
            null, null, null), null, null, null, null, null));
        final Page selected = assembler.assemble(new SystemPageInput("index", HEADER, model(), List.of(), null,
            "SYSTEM:context-map", null, EnumSet.of(SectionId.CONTEXT)));

        assertThat(empty.sections()).isEmpty();
        assertThat(selected.contents()).containsExactly(SectionId.CONTEXT);
    }

    @Test
    @DisplayName("zeigt unter den Diagrammen die Legende der Systeme mit Farbe, Titel und Herkunft")
    void shouldShowTheLegendOfTheSystems() {
        final SystemMembership billing = new SystemMembership("billing", "Billing", SystemMembership.Origin.CATALOG,
            SystemColor.at(0));
        final SystemMembership shop = new SystemMembership("shop", "shop", SystemMembership.Origin.WORKSPACE,
            SystemColor.at(1));
        final SystemModel base = model();
        final SystemModel model = new SystemModel(List.of(base.participants().getFirst(),
            new SystemParticipant.ApplicationParticipant("orders", null, null, null),
            new SystemParticipant.ApplicationParticipant("archive", null, null, null)), base.interfaceRelations(),
            null, base.findings()).withGroups(new SystemGroups(List.of(billing, shop), Map.of(
                MemberRef.external("bank"), billing, MemberRef.application("orders"), shop)), List.of());

        final Page page = assembler.assemble(new SystemPageInput("index", HEADER, model, List.of(), null,
            "SYSTEM:context-map", "SYSTEM:components", null));

        final List<Block> blocks = section(page, SectionId.CONTEXT).blocks();
        assertThat(blocks).hasSize(3);
        final Block.Group legend = (Block.Group) blocks.get(2);
        assertThat(legend.title()).isEqualTo(Text.of(TextKey.COL_PRODUCT_SYSTEM));
        final Block.Table table = (Block.Table) legend.blocks().getFirst();
        assertThat(table.rows()).hasSize(3);
        assertThat(table.rows().get(0)).containsExactly(Cell.color("#0A47B5"), Cell.of("Billing"),
            Cell.of(TextKey.ORIGIN_CATALOG));
        assertThat(table.rows().get(1)).containsExactly(Cell.color("#853D00"), Cell.of("shop"),
            Cell.of(TextKey.ORIGIN_WORKSPACE));
        assertThat(table.rows().get(2).get(1)).isEqualTo(Cell.of(TextKey.SYSTEM_NONE));
        assertThat(legend.blocks().get(1)).isEqualTo(new Block.Paragraph(Text.of(TextKey.SYSTEM_LEGEND_NOTE)));

        final SystemModel all = new SystemModel(List.of(base.participants().getFirst()), null, null, null)
            .withGroups(new SystemGroups(List.of(billing), Map.of(MemberRef.frontend("bank"), billing)), List.of());
        final Block.Group alone = (Block.Group) section(assembler.assemble(new SystemPageInput("index", HEADER, all,
            List.of(), null, "SYSTEM:context-map", null, null)), SectionId.CONTEXT).blocks().get(1);
        assertThat(((Block.Table) alone.blocks().getFirst()).rows()).hasSize(1);
        assertThat(assembler.assemble(new SystemPageInput("index", HEADER, model, List.of(), null, null, null,
            null)).contents()).doesNotContain(SectionId.CONTEXT);
    }

    private static SystemPageInput input(final List<SystemPageInput.ApplicationEntry> applications) {
        return new SystemPageInput("index", HEADER, model(), applications, List.of(new UnusedInterface("orders",
            "com.example.OrdersQueryApi", UnusedInterface.Certainty.CONSUMER_UNDETERMINED)), "SYSTEM:context-map",
            "SYSTEM:components", null);
    }

    private static SystemModel model() {
        return new SystemModel(List.of(new SystemParticipant.ExternalParticipant(new ExternalSystem("bank",
                ExternalSystem.Kind.PARTNER, "Pays", null, SystemStatus.PLANNED))),
            List.of(new InterfaceRelation(new InterfaceRelation.End("orders", TypeRef.of("com.example.BankClient")),
                new InterfaceRelation.End("bank", null), new InterfaceRelation.Declared(null))), null,
            List.of(SystemFinding.of(SystemFinding.Category.INTERFACE_WITHOUT_CONSUMER, "orders", "OrdersQueryApi",
                "orders offers OrdersQueryApi")), null,
            List.of(new ChannelRelation("orders", "billing", "orders.placed", new MessageChannel.Technology("JMS"))));
    }

    @Test
    @DisplayName("shows the environment matrix linked to the trees of resources and the catalogue")
    void shouldShowDeploymentAndCatalog() {
        final Resource workload = new Resource("Deployment", "apps", "order", "shop", null, null, null,
            new ResourceConcept.Workload(ImageRef.parse("example/order:1.4"), 1, null, null, null, null, null, null,
                false), "orders");
        final DeploymentModel deployment = new DeploymentModel(null, List.of(new Environment("test", List.of("test"),
            "shop", null), new Environment("prod", List.of("prod"), "shop", null)), List.of(new Delivery("a",
                new Delivery.ChartSource("r", null, "main", "abc", "charts/order", "order", "1.2.0", ""), null, "shop",
                "test", null, List.of("orders"), Delivery.Rendering.RENDERED, null, List.of(workload)),
            new Delivery("b", new Delivery.ChartSource("r", null, "main", "abc", "charts/order", "order", "1.2.0",
                ""), null, "shop", "prod", null, List.of("orders"), Delivery.Rendering.NOT_RENDERED, null, null)),
            null, null, null, null);
        final Catalog catalog = new Catalog(List.of(new CatalogEntry(CatalogEntry.Kind.COMPONENT, "orders", null,
            null, "team-a", "shop", null, null, null, Map.of("Wiki", "https://wiki.example.com/orders"),
            null, null, null, null, "catalog-info.yaml"),
            new CatalogEntry(CatalogEntry.Kind.LOCATION, "all", null, null, null, null, null, null, null, null, null,
                null, null, null, "all.yaml")), null);
        final SystemModel model = model().withDeployment(deployment.withAnalyses(List.of(), List.of(), List.of(
            new MeshCheck.MeshRule("orders", "payment", "test", MeshCheck.Kind.CONNECTION, "3 retries",
                "VirtualService/payment"))), catalog, List.of());

        final Page page = assembler.assemble(new SystemPageInput("index", HEADER, model, null, null, null, null,
            null));

        final Block.Table matrix = table(page, SectionId.SYSTEM_DEPLOYMENT);
        assertThat(matrix.columns()).extracting(Text::literal).containsExactly(null, "prod", "test");
        assertThat(matrix.rows()).singleElement().satisfies(row -> {
            assertThat(row.get(0).text().literal()).isEqualTo("orders");
            assertThat(row.get(1).text().key()).isEqualTo(TextKey.DEPLOYMENT_NOT_RENDERED);
            assertThat(row.get(1).link()).isEqualTo("diagram:SYSTEM:deployment-prod-orders");
            assertThat(row.get(2).text().literal()).isEqualTo("order 1.2.0 · 1.4");
        });
        assertThat(table(page, SectionId.CATALOG).rows()).singleElement()
            .satisfies(row -> {
                assertThat(row.get(3).text().literal()).isEqualTo("team-a");
                assertThat(row.get(5)).isEqualTo(Cell.of("Wiki").linked("https://wiki.example.com/orders"));
            });
        assertThat(section(page, SectionId.SYSTEM_DEPLOYMENT).blocks()).hasSize(3).element(1)
            .isEqualTo(new Block.Paragraph(Text.of(TextKey.MESH_INTRO)));
        assertThat(((Block.Table) section(page, SectionId.SYSTEM_DEPLOYMENT).blocks().get(2)).rows())
            .singleElement().satisfies(row -> {
                assertThat(row.get(2).link()).isEqualTo("diagram:SYSTEM:deployment-test-orders");
                assertThat(row.get(3).text().key()).isEqualTo(TextKey.MESH_CONNECTION);
                assertThat(row.get(4).text().literal()).isEqualTo("3 retries");
            });
        assertThat(SectionId.SYSTEM_DEPLOYMENT.anchor()).isEqualTo("deployment");
        assertThat(SectionId.ofAnchor("deployment")).contains(SectionId.DEPLOYMENT);
    }

    @Test
    @DisplayName("zeigt die Prozesse in den Umgebungen mit Link auf den Prozess und markiert abweichende Versionen")
    void shouldShowTheProcessesInTheEnvironments() {
        final Delivery test = new Delivery("a", new Delivery.ChartSource("r", null, "main", "abc", "charts/order",
            "order", "1.2.0", ""), null, "shop", "test", null, List.of("orders"), Delivery.Rendering.RENDERED, null,
            List.of());
        final Delivery prod = new Delivery("b", new Delivery.ChartSource("r", null, "main", "abc", "charts/order",
            "order", "1.3.0", ""), null, "shop", "prod", null, List.of("orders"), Delivery.Rendering.RENDERED, null,
            List.of());
        final DeploymentModel deployment = new DeploymentModel(null, List.of(new Environment("test", List.of("test"),
            "shop", null), new Environment("prod", List.of("prod"), "shop", null)), List.of(test, prod), null, null,
            null, null);
        final SystemModel model = model().withDeployment(deployment, null, List.of()).withProcessLinks(List.of(
            new ProcessLink("orders", "ordering", "Ordering", true, null, null, null, null),
            new ProcessLink("billing", "invoice", null, true, null, null, null, null)));

        final Page page = assembler.assemble(new SystemPageInput("index", HEADER, model, List.of(
            new SystemPageInput.ApplicationEntry("orders", "1.0", "orders/architecture", null)), null, null, null,
            null));

        final List<Block> blocks = section(page, SectionId.SYSTEM_DEPLOYMENT).blocks();
        assertThat(blocks.get(1)).isEqualTo(new Block.Paragraph(Text.of(TextKey.PROCESS_ENVIRONMENTS_INTRO)));
        final Block.Table processes = (Block.Table) blocks.get(2);
        assertThat(processes.columns()).extracting(Text::key).startsWith(TextKey.COL_PROCESS, TextKey.COL_APPLICATION);
        assertThat(processes.columns()).extracting(Text::literal).endsWith("prod", "test");
        // the process of an application that is not delivered has no row
        assertThat(processes.rows()).singleElement().satisfies(row -> {
            assertThat(row.get(0).text().literal()).isEqualTo("Ordering (ordering)");
            assertThat(row.get(0).link()).isEqualTo("page:orders/architecture#process-ordering");
            assertThat(row.get(1).text().literal()).isEqualTo("orders");
            // the environments come in their order; test differs from prod before it
            assertThat(row.get(2).text().literal()).isEqualTo("order 1.3.0");
            assertThat(row.get(2).link()).isEqualTo("diagram:SYSTEM:deployment-prod-orders");
            assertThat(row.get(3).text()).isEqualTo(Text.of(TextKey.VERSION_DIFFERS, "order 1.2.0"));
            assertThat(row.get(3).link()).isEqualTo("diagram:SYSTEM:deployment-test-orders");
        });
    }

    @Test
    @DisplayName("dreht Matrix und Prozesse ab acht Umgebungen und gruppiert die Umgebungen nach Namensanfang")
    void shouldTurnManyEnvironmentsIntoGroupedRows() {
        final List<String> names = List.of("dev-a", "dev-b", "dev-c", "dev-d", "test-1", "test-2", "prod-eu",
            "prod-us", "demo");
        final List<Environment> environments = names.stream().map(name -> new Environment(name, List.of(name),
            "shop-" + name, null)).toList();
        final List<Delivery> deliveries = names.stream().map(name -> new Delivery("order-" + name,
            new Delivery.ChartSource("r", null, "main", "abc", "charts/order", "order",
                name.startsWith("prod") ? "1.3.0" : "1.2.0", ""), null, "shop-" + name, name, null,
            List.of("orders"), Delivery.Rendering.RENDERED, null, List.of())).toList();
        final SystemModel model = model().withDeployment(new DeploymentModel(null, environments, deliveries, null,
            null, null, null), null, List.of()).withProcessLinks(List.of(new ProcessLink("orders", "ordering",
                "Ordering", true, null, null, null, null)));

        final Page page = assembler.assemble(new SystemPageInput("index", HEADER, model, List.of(
            new SystemPageInput.ApplicationEntry("orders", "1.0", "orders/architecture", null)), null, null, null,
            null));

        final List<Block> blocks = section(page, SectionId.SYSTEM_DEPLOYMENT).blocks();
        final List<Block.Group> groups = blocks.stream().filter(Block.Group.class::isInstance)
            .map(Block.Group.class::cast).toList();
        // matrix and processes, each in the groups dev, prod, test and the further environments
        assertThat(groups).hasSize(8);
        assertThat(groups.subList(0, 4)).extracting(Block.Group::title).containsExactly(
            Text.of(TextKey.ENVIRONMENT_GROUP, "dev", "4"), Text.of(TextKey.ENVIRONMENT_GROUP, "prod", "2"),
            Text.of(TextKey.ENVIRONMENT_GROUP, "test", "2"), Text.of(TextKey.ENVIRONMENT_GROUP_FURTHER, "1"));
        final Block.Table matrix = (Block.Table) groups.getFirst().blocks().getFirst();
        assertThat(matrix.columns()).containsExactly(Text.of(TextKey.COL_ENVIRONMENT), Text.literal("orders"));
        assertThat(matrix.rows()).extracting(row -> row.get(0).text().literal()).containsExactly("dev-a", "dev-b",
            "dev-c", "dev-d");
        assertThat(matrix.rows().getFirst().get(1).link()).isEqualTo("diagram:SYSTEM:deployment-dev-a-orders");
        assertThat(blocks.get(4)).isEqualTo(new Block.Paragraph(Text.of(TextKey.PROCESS_ENVIRONMENTS_INTRO)));
        final Block.Table prod = (Block.Table) groups.get(5).blocks().getFirst();
        assertThat(prod.columns()).containsExactly(Text.of(TextKey.COL_ENVIRONMENT), Text.literal("orders · Ordering"));
        // prod-eu comes after dev-d and differs from it; prod-us after prod-eu does not
        assertThat(prod.rows()).extracting(row -> row.get(1).text()).containsExactly(
            Text.of(TextKey.VERSION_DIFFERS, "order 1.3.0"), Text.literal("order 1.3.0"));
    }

    private static Section section(final Page page, final SectionId id) {
        return page.sections().stream().filter(section -> section.id() == id).findFirst().orElseThrow();
    }

    private static Block.Table table(final Page page, final SectionId id) {
        return (Block.Table) section(page, id).blocks().get(0);
    }
}
