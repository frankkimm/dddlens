package de.kimmlingen.dddlens.domain.documentation;

import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.deployment.Delivery;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.Environment;
import de.kimmlingen.dddlens.domain.deployment.ImageRef;
import de.kimmlingen.dddlens.domain.deployment.PropertyValues;
import de.kimmlingen.dddlens.domain.deployment.Reachability;
import de.kimmlingen.dddlens.domain.deployment.Resource;
import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import de.kimmlingen.dddlens.domain.source.SourceLocation;
import de.kimmlingen.dddlens.domain.source.SourceRef;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("DeploymentSections")
class DeploymentSectionsTest {

    private static final PageHeader HEADER = new PageHeader("orders", null, null, "0.3.0");

    private static SystemModel system() {
        final Map<String, String> limits = new LinkedHashMap<>();
        limits.put("memory", "1Gi");
        limits.put("cpu", "1");
        final Resource workload = new Resource("Deployment", "apps", "orders", "shop", null, null,
            "templates/deployment.yaml",
            new ResourceConcept.Workload(ImageRef.parse("example/orders:1.4"), 2, limits, null,
                List.of(new ResourceConcept.Probe("liveness", "/q/health", "8080")), null, null, null, false),
            "orders").at(7);
        final Resource service = new Resource("Service", "", "orders", "shop", null, null, null,
            new ResourceConcept.ServiceEndpoint(Map.of("app", "orders"), null), "orders");
        final DeploymentModel deployment = new DeploymentModel(null, List.of(new Environment("test",
            List.of("test"), "shop", null)), List.of(new Delivery("a", new Delivery.ChartSource("r", null, "main",
                "0123456789abcdef", "charts/orders", "orders", "1.2.0", ""), null, "shop", "test", null,
                List.of("orders"), Delivery.Rendering.RENDERED, null, List.of(workload, service))), null, null, null,
            null);
        return new SystemModel(null, null, null, null, null, null, null, null).withDeployment(deployment,
            Catalog.NONE, List.of());
    }

    private static Page page() {
        return new Page("orders", Text.of(TextKey.PAGE_APPLICATION, "orders"), HEADER, List.of(
            Section.of(SectionId.OVERVIEW, List.of(new Block.Paragraph(Text.literal("x"))), List.of()).orElseThrow(),
            Section.of(SectionId.FINDINGS, List.of(new Block.Paragraph(Text.literal("y"))), List.of()).orElseThrow()));
    }

    @Test
    @DisplayName("places environments and workloads of the application before the findings")
    void shouldAddSectionBeforeFindings() {
        final Page page = DeploymentSections.withDeployment(page(), system(), "orders", null);

        assertThat(page.contents()).containsExactly(SectionId.OVERVIEW, SectionId.DEPLOYMENT, SectionId.FINDINGS);
        final Section section = page.sections().get(1);
        final Block.Table environments = (Block.Table) section.blocks().get(0);
        assertThat(environments.rows()).singleElement().satisfies(row -> {
            assertThat(row.get(0).link()).isEqualTo("diagram:SYSTEM:deployment-test-orders");
            assertThat(row.get(2).text().literal()).isEqualTo("orders 1.2.0 (main 01234567)");
            assertThat(row.get(2).link()).startsWith(SourceRef.PREFIX);
            assertThat(row.get(3).text().literal()).isEqualTo("2");
        });
        final Block.Table workloads = (Block.Table) section.blocks().get(1);
        assertThat(workloads.rows()).singleElement().satisfies(row -> {
            assertThat(row.get(1).text().literal()).isEqualTo("Deployment/orders");
            assertThat(SourceRef.parse(row.get(1).link())).hasValue(SourceRef.file("r", "0123456789abcdef",
                "charts/orders/templates/deployment.yaml", 7, null));
            assertThat(row.get(4).text().literal()).isEqualTo("cpu 1, memory 1Gi");
            assertThat(row.get(5).text().literal()).isEqualTo("liveness");
        });
    }

    @Test
    @DisplayName("leaves the page alone without deliveries, for other applications and when the section is not chosen")
    void shouldLeavePageAlone() {
        final Page page = page();

        assertThat(DeploymentSections.withDeployment(page, null, "orders", null)).isSameAs(page);
        assertThat(DeploymentSections.withDeployment(page, system(), "billing", null)).isSameAs(page);
        assertThat(DeploymentSections.withDeployment(page, system(), "orders", EnumSet.of(SectionId.OVERVIEW)))
            .isSameAs(page);
    }

    @Test
    @DisplayName("lists the properties per environment after the operations, secrets without value")
    void shouldListThePropertiesPerEnvironment() {
        final SystemModel system = system();
        final SourceLocation chart = new SourceLocation("r", "main", "abc", "charts/orders/values.yaml", 2);
        final SourceLocation stage = new SourceLocation("d", "main", null, "env/test/values.yaml", 5);
        final DeploymentModel deployment = system.deployment().withAnalyses(List.of(
            new PropertyValues("orders", "orders.queue", List.of(new PropertyValues.EnvironmentValue("test", "prod",
                "orders-test", PropertyValues.Source.CONFIGURATION, "QUEUE", "ConfigMap/orders queue", List.of(chart,
                    stage))), List.of("orders")),
            new PropertyValues("orders", "db.password", List.of(new PropertyValues.EnvironmentValue("test", "prod",
                null, PropertyValues.Source.SECRET, "DB_PASSWORD", "Secret/db password", null)), null),
            new PropertyValues("orders", "region", List.of(new PropertyValues.EnvironmentValue("test", "prod", "eu",
                PropertyValues.Source.FILE, null, null, null), new PropertyValues.EnvironmentValue("prod", "prod",
                    null, PropertyValues.Source.NONE, null, null, null)), null),
            new PropertyValues("billing", "other", List.of(new PropertyValues.EnvironmentValue("test", "prod", "x",
                PropertyValues.Source.FILE, null, null, null)), null)), null, null);
        final SystemModel withProperties = system.withDeployment(deployment, Catalog.NONE, List.of());

        final Page page = DeploymentSections.withDeployment(page(), withProperties, "orders", null);

        assertThat(page.contents()).containsExactly(SectionId.OVERVIEW, SectionId.DEPLOYMENT,
            SectionId.ENVIRONMENT_PROPERTIES, SectionId.FINDINGS);
        final Block.Table table = (Block.Table) page.sections().get(2).blocks().getFirst();
        assertThat(table.rows()).hasSize(4);
        assertThat(table.rows().get(0)).satisfies(row -> {
            assertThat(row.get(0).text().literal()).isEqualTo("orders.queue");
            assertThat(row.get(1).link()).isEqualTo("diagram:SYSTEM:deployment-test-orders");
            assertThat(row.get(2).text().literal()).isEqualTo("orders-test");
            assertThat(row.get(3).text().arguments()).containsExactly("QUEUE", "(ConfigMap/orders queue)");
            // the file applied last wins
            assertThat(row.get(5).text().literal()).isEqualTo("env/test/values.yaml:5");
            assertThat(SourceRef.parse(row.get(5).link())).hasValue(SourceRef.file("d", "main",
                "env/test/values.yaml", 5, null));
            assertThat(row.get(6).text().literal()).isEqualTo("orders");
        });
        assertThat(table.rows().get(1).get(2).text().key()).isEqualTo(TextKey.PROPERTY_SECRET_VALUE);
        assertThat(table.rows().get(2).get(3).text().key()).isEqualTo(TextKey.PROPERTY_FROM_PROFILE);
        assertThat(table.rows().get(2).get(3).text().arguments()).containsExactly("prod");
        assertThat(table.rows().get(2).get(5).text().literal()).isEmpty();
        assertThat(table.rows().get(3).get(2).text().key()).isEqualTo(TextKey.PROPERTY_WITHOUT_VALUE);
        assertThat(DeploymentSections.withDeployment(page(), withProperties, "orders",
            EnumSet.of(SectionId.ENVIRONMENT_PROPERTIES)).contents()).containsExactly(SectionId.OVERVIEW,
                SectionId.ENVIRONMENT_PROPERTIES, SectionId.FINDINGS);
    }

    @Test
    @DisplayName("links every origin of a value: the entry of the template, the configuration file and the code")
    void shouldLinkTheOriginsOfAValue() {
        final SystemModel system = system();
        final SourceLocation entry = new SourceLocation("r", "main", "abc", "charts/orders/templates/deployment.yaml",
            21);
        final DeploymentModel deployment = system.deployment().withAnalyses(List.of(
            new PropertyValues("orders", "orders.queue", List.of(new PropertyValues.EnvironmentValue("test", "prod",
                "orders-test", PropertyValues.Source.VARIABLE, "QUEUE", null, null,
                "orders/src/main/resources/application.yaml:13", List.of(entry))), null,
                List.of("com.example.OrderClient#queue")),
            new PropertyValues("orders", "region", List.of(new PropertyValues.EnvironmentValue("test", "prod", "eu",
                PropertyValues.Source.FILE, null, null, null, "src/main/resources/application-prod.yaml:4")), null),
            new PropertyValues("orders", "timeout", List.of(new PropertyValues.EnvironmentValue("test", "prod", "5s",
                PropertyValues.Source.DEFAULT, null, null, null)), null,
                List.of("com.example.OrderClient$Settings#timeout")),
            new PropertyValues("orders", "name", List.of(new PropertyValues.EnvironmentValue("test", "prod", "x",
                PropertyValues.Source.FILE, null, null, null, "application.yaml:2")), null)), null, null);

        final Page page = DeploymentSections.withDeployment(page(), system.withDeployment(deployment, Catalog.NONE,
            List.of()), "orders", null);

        final Block.Table table = (Block.Table) page.sections().get(2).blocks().getFirst();
        assertThat(table.columns()).extracting(Text::key).contains(TextKey.COL_CONFIGURATION_FILE);
        final List<Cell> variable = table.rows().get(0);
        // the variable leads to its entry in the template of the chart
        assertThat(SourceRef.parse(variable.get(3).link())).hasValue(SourceRef.file("r", "abc",
            "charts/orders/templates/deployment.yaml", 21, null));
        // the line of the configuration file that writes the placeholder, in the sources of the application
        assertThat(variable.get(4).text().literal()).isEqualTo("orders/src/main/resources/application.yaml:13");
        assertThat(SourceRef.parse(variable.get(4).link())).hasValue(SourceRef.file(
            "orders/src/main/resources/application.yaml", 13));
        // the place in the code that reads it
        assertThat(SourceRef.parse(variable.get(6).link())).hasValue(SourceRef.type("com.example.OrderClient", 0));
        assertThat(SourceRef.parse(table.rows().get(1).get(3).link())).hasValue(SourceRef.file(
            "src/main/resources/application-prod.yaml", 4));
        // the default of the code leads to the code that names it
        assertThat(SourceRef.parse(table.rows().get(2).get(3).link())).hasValue(SourceRef.type(
            "com.example.OrderClient$Settings", 0));
        // a file known only by its name has no link
        assertThat(table.rows().get(3).get(4).link()).isNull();
        assertThat(table.rows().get(3).get(3).link()).isNull();
    }

    @Test
    @DisplayName("lists the paths from outside with the operations they reach and marks management endpoints")
    void shouldListTheReachability() {
        final SystemModel system = system();
        final DeploymentModel deployment = system.deployment().withAnalyses(null, List.of(
            new Reachability.Reach("orders", "test", "Ingress/shop", List.of("shop.example.com"), "/api",
                List.of("GET /api/orders"), false),
            new Reachability.Reach("orders", "test", "Ingress/shop", List.of("shop.example.com"), "/q", null, true),
            new Reachability.Reach("billing", "test", "Ingress/shop", null, "/billing", null, false)), null);

        final Page page = DeploymentSections.withDeployment(page(), system.withDeployment(deployment, Catalog.NONE,
            List.of()), "orders", null);

        final Block.Table table = (Block.Table) page.sections().get(1).blocks().get(2);
        assertThat(table.rows()).hasSize(2);
        assertThat(table.rows().get(0)).satisfies(row -> {
            assertThat(row.get(0).link()).isEqualTo("diagram:SYSTEM:deployment-test-orders");
            assertThat(row.get(1).text().literal()).isEqualTo("Ingress/shop");
            assertThat(row.get(2).text().literal()).isEqualTo("shop.example.com");
            assertThat(row.get(3).text().literal()).isEqualTo("/api");
            assertThat(row.get(4).text().literal()).isEqualTo("GET /api/orders");
            assertThat(row.get(5).text().literal()).isEmpty();
        });
        assertThat(table.rows().get(1).get(4).text().key()).isEqualTo(TextKey.REACH_NO_OPERATION);
        assertThat(table.rows().get(1).get(5).text().key()).isEqualTo(TextKey.REACH_MANAGEMENT);
    }

    @Test
    @DisplayName("verlinkt erreichte Operationen auf den Abschnitt der angebotenen Schnittstelle, Präfix und Platzhalter-Namen egal")
    void shouldLinkReachedOperationsToTheirInterface() {
        final SystemModel system = system();
        final DeploymentModel deployment = system.deployment().withAnalyses(null, List.of(
            new Reachability.Reach("orders", "test", "Ingress/shop", List.of("shop.example.com"), "/api",
                List.of("GET /api/orders/{orderId}"), false),
            new Reachability.Reach("orders", "test", "Ingress/other", null, "/other", List.of("GET /other"),
                false)), null);
        final Section offered = Section.sub("interface-orderapi", Text.of(TextKey.SUB_OFFERED, "OrderApi"),
            List.of(Block.Table.of(List.of(Text.of(TextKey.COL_OPERATION), Text.of(TextKey.COL_METHOD),
                Text.of(TextKey.COL_PATH)), List.of(List.of(Cell.code("find"), Cell.of("GET"),
                    Cell.code("/orders/{id}")))).orElseThrow()), List.of()).orElseThrow();
        final Page withInterfaces = new Page("orders", Text.of(TextKey.PAGE_APPLICATION, "orders"), HEADER, List.of(
            Section.of(SectionId.INTERFACES, List.of(), List.of(offered)).orElseThrow(),
            Section.of(SectionId.FINDINGS, List.of(new Block.Paragraph(Text.literal("y"))), List.of()).orElseThrow()));

        final Page page = DeploymentSections.withDeployment(withInterfaces, system.withDeployment(deployment,
            Catalog.NONE, List.of()), "orders", null);

        final Block.Table table = (Block.Table) page.sections().get(1).blocks().get(2);
        assertThat(table.rows().get(0).get(4).link()).isEqualTo("#interface-orderapi");
        assertThat(table.rows().get(1).get(4).link()).isNull();
    }
}
