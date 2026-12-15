package de.kimmlingen.dddlens.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.ViewQuery;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The systems the boxes of the overview belong to at the example {@code system-groups}: the outline of each box in
 * the color of its system, the same color in every drawing, in the web UI and on the page, and the legend.
 */
@DisplayName("Systems of the boxes of the overview")
class SystemGroupsAcceptanceTest {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"))
        .toAbsolutePath().normalize();

    private static final Set<String> OUTPUTS = Set.of(".nomnoml", ".puml", ".html", ".json", ".md");

    private static final String BILLING = "#0A47B5";

    private static final String SHOP = "#853D00";

    private static final String WORKSPACE = """
        version: 1
        catalogs:
          - %2$s/catalog/catalog-info.yaml
        system:
          output: system
          formats: [nomnoml, plantuml, html, svg]
          svg:
            sources: [plantuml, nomnoml]
            isolation: in-process
        applications:
          - name: order-adapters
            analysis: com.example.examples:order-adapters:1.0
            config: %1$s/order-adapters/dddlens.yaml
            output: order-adapters
            classification: core
            system: shop
          - name: payment
            analysis: com.example.examples:payment:1.0
            config: %1$s/payment/dddlens.yaml
            output: payment
            classification: core
          - name: ledger
            analysis: com.example.examples:contracts-ledger:1.0
            config: %1$s/contracts-ledger/dddlens.yaml
            output: ledger
            system: billing
          - name: invoicing
            analysis: com.example.examples:process-client:1.0
            config: %1$s/process-client/dddlens.yaml
            output: invoicing
        frontends:
          - name: shop-web
            directory: %1$s/shop-web
            system: shop
            apis:
              - %1$s/shop-web/api/orders-api.yaml
              - %1$s/shop-web/api/payment-api.yaml
            prefixes:
              - { prefix: /api/orders-service, application: order-adapters, rewrite: "" }
              - { prefix: /api/payment-service, application: payment, rewrite: "" }
        externalSystems:
          - name: bank
            kind: partner
            system: billing
          - name: fraud-check
            kind: partner
            status: planned
            system: shop
          - name: mail
            kind: partner
        relations:
          - from: payment
            client: BankRestClient
            to: bank
        """;

    private static DddlensRunner runner;
    private static Path folder;
    private static JsonNode system;

    @BeforeAll
    static void run() throws IOException {
        folder = Examples.output("system-groups");
        Files.createDirectories(folder);
        // relative to the workspace, so that the outputs compared with the golden files name no folder of a machine
        final String examples = folder.toAbsolutePath().normalize().relativize(EXAMPLES).toString().replace('\\',
            '/');
        final Path workspace = Files.writeString(folder.resolve("dddlens-workspace.yaml"),
            WORKSPACE.formatted(examples, examples + "/system-groups"), StandardCharsets.UTF_8);
        runner = new DddlensRunner(ExampleArtifactResolution.examples(), new ClasspathRenderers(Set.of()));
        final WorkspaceResult result = runner.runWorkspace().execute(new RunWorkspaceCommand(workspace, null, null,
            null));
        assertThat(result.applications()).noneMatch(application -> application.failed());
        assertThat(result.system().failure()).isNull();
        runner.openWorkspace().execute(workspace);
        system = new ObjectMapper().readTree(folder.resolve("system/system.json").toFile());
        // every picture is rendered, nothing else is an error either
        assertThat(system.path("findings").findValuesAsText("severity")).doesNotContain("error");
    }

    private static String read(final String name) throws IOException {
        return Files.readString(folder.resolve("system").resolve(name), StandardCharsets.UTF_8);
    }

    private static String systemOf(final JsonNode nodes, final String name) {
        for (final JsonNode node : nodes) {
            if (node.path("name").asText().equals(name)) {
                return node.path("system").asText(null);
            }
        }
        throw new AssertionError("no " + name + " in " + nodes);
    }

    @Test
    @DisplayName("gives each box its system: the workspace before the catalogue, none without one")
    void shouldAssignTheSystems() {
        assertThat(system.path("systems").toString()).isEqualTo("[{\"name\":\"billing\",\"title\":\"Billing\","
            + "\"origin\":\"workspace\",\"color\":\"" + BILLING + "\"},{\"name\":\"shop\",\"title\":\"shop\","
            + "\"origin\":\"workspace\",\"color\":\"" + SHOP + "\"}]");
        final JsonNode participants = system.path("participants");
        assertThat(systemOf(participants, "order-adapters")).isEqualTo("shop");
        assertThat(systemOf(participants, "payment")).isEqualTo("billing");
        assertThat(systemOf(participants, "ledger")).isEqualTo("billing");
        assertThat(systemOf(participants, "invoicing")).isNull();
        assertThat(systemOf(participants, "bank")).isEqualTo("billing");
        assertThat(systemOf(participants, "fraud-check")).isEqualTo("shop");
        assertThat(systemOf(participants, "mail")).isNull();
        assertThat(systemOf(system.path("frontends"), "shop-web")).isEqualTo("shop");
        final List<String> differs = new ArrayList<>();
        system.path("findings").forEach(finding -> {
            if ("system-differs-from-catalog".equals(finding.path("category").asText())) {
                differs.add(finding.path("severity").asText() + " " + finding.path("message").asText());
            }
        });
        assertThat(differs).containsExactly("info ledger belongs to the system billing in the workspace, its"
            + " component in the catalogue to accounting; the workspace wins, align the two");
    }

    @Test
    @DisplayName("shows the same colour per system in nomnoml, PlantUML, the web UI and on the page, with a legend")
    void shouldShowTheSameColorEverywhere() throws IOException {
        assertThat(read("system-context-map.nomnoml")).contains("stroke=" + BILLING, "stroke=" + SHOP,
            "[<LGs0> Billing]", "[<LGs1> shop]", "[<LGnone> without system]",
            "Each box is a bounded context of its own", "dashed stroke=" + SHOP);
        assertThat(read("system-context-map.puml")).contains("line:" + BILLING.substring(1),
            "line:" + SHOP.substring(1), "|<#FFFFFF> <color:" + BILLING + ">**Billing**</color> |",
            "<<outlineddashed>> as ", "#F5F5F5;line:" + SHOP.substring(1));
        assertThat(read("system-components.svg")).containsIgnoringCase(BILLING).containsIgnoringCase(SHOP);
        // the outline of a box in a system is 3 px wide
        assertThat(read("system-components.plantuml.svg")).containsIgnoringCase(BILLING).containsIgnoringCase(SHOP)
            .containsIgnoringCase("stroke:" + BILLING + ";stroke-width:3");
        // the legend of the systems is part of the pictures; the report has no table of its own (decision A19)
        assertThat(read("index.html")).doesNotContain("<h3>Systems</h3>");

        final View.System overview = (View.System) runner.loadView().execute(new ViewQuery.System());
        assertThat(overview.nodes()).filteredOn(node -> node.ref().label().equals("payment")).singleElement()
            .extracting(View.Node::systemColor).isEqualTo(BILLING);
        assertThat(overview.nodes()).filteredOn(node -> node.ref().label().equals("shop-web")).singleElement()
            .extracting(View.Node::systemColor).isEqualTo(SHOP);
        assertThat(overview.nodes()).filteredOn(node -> node.ref().label().equals("fraud-check")).singleElement()
            .satisfies(node -> {
                assertThat(node.style()).isEqualTo("PLANNED");
                assertThat(node.systemColor()).isEqualTo(SHOP);
            });
        assertThat(overview.nodes()).filteredOn(node -> node.ref().label().equals("mail")).singleElement()
            .extracting(View.Node::system).isNull();
        assertThat(overview.systems()).extracting(View.SystemLegendRow::color).containsExactly(BILLING, SHOP, null);
        final View.Frontend web = (View.Frontend) runner.loadView().execute(new ViewQuery.Frontend("shop-web"));
        assertThat(web.system()).isEqualTo(new View.SystemLegendRow("shop", "shop", "workspace", SHOP));
        GoldenFiles.assertMatches(folder.resolve("system"), "system-groups", OUTPUTS);
    }

    @Test
    @DisplayName("leaves a workspace without systems as it is")
    void shouldLeaveWorkspaceWithoutSystemsAsItIs() throws IOException {
        final Path plain = Examples.output("system-groups-none");
        Files.createDirectories(plain);
        final String examples = EXAMPLES.toString().replace('\\', '/');
        final Path workspace = Files.writeString(plain.resolve("dddlens-workspace.yaml"), """
            version: 1
            system:
              output: system
            applications:
              - name: payment
                analysis: com.example.examples:payment:1.0
                config: %1$s/payment/dddlens.yaml
                output: payment
            externalSystems:
              - name: bank
                kind: partner
            """.formatted(examples), StandardCharsets.UTF_8);

        final WorkspaceResult result = new DddlensRunner(ExampleArtifactResolution.examples()).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, null, null));

        assertThat(result.system().failure()).isNull();
        final String json = Files.readString(plain.resolve("system/system.json"), StandardCharsets.UTF_8);
        assertThat(json).doesNotContain("\"systems\"", "\"system\"");
        assertThat(Files.readString(plain.resolve("system/system-context-map.nomnoml"), StandardCharsets.UTF_8))
            .doesNotContain("LGs", "LGnone", "stroke=#0A47B5", "bounded context of its own");
    }
}
