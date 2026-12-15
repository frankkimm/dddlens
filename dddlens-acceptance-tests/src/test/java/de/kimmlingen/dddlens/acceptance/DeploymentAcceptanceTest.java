package de.kimmlingen.dddlens.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.adapter.out.output.export.json.SystemExportReaderAdapter;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.recording.model.SettingsCommand;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.application.workspace.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.deployment.DeploymentComparison;
import de.kimmlingen.dddlens.domain.deployment.EnvironmentMatrix;
import de.kimmlingen.dddlens.domain.diff.SystemDiffService;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import de.kimmlingen.dddlens.testsupport.GitFixture;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Deliveries at neutral fixtures: definitions of a GitOps tool in one repository, charts on a branch and a tag in
 * another, a catalogue; the applications are the examples {@code order-adapters} and {@code events-config}.
 */
@DisplayName("Operations: deliveries, tree of resources and catalogue")
class DeploymentAcceptanceTest {

    private static final Path RESOURCES = Path.of("src/test/resources/deployment").toAbsolutePath().normalize();

    /** The repository and commit shipping is analysed at, so that the links into its sources stay the same. */
    private static final String SHIPPING_REPOSITORY = "https://github.com/example/shipping";

    private static final String SHIPPING_COMMIT = "0123456789abcdef0123456789abcdef01234567";

    private static Path folder;

    private static JsonNode system;

    @BeforeAll
    static void run() throws IOException {
        folder = Examples.output("deployment");
        final Path repositories = folder.resolve("repositories");
        // named like the URLs of the definitions, so that one mapping of the prefix reaches all of them
        for (final String name : List.of("charts", "shop-deploy")) {
            GitFixture.repository(RESOURCES.resolve("repositories").resolve(name), repositories.resolve(name + ".git"));
        }
        // a file of the catalogue named by the web address of this repository, reached over the same mapping
        GitFixture.repository(RESOURCES.resolve("repositories/catalog"), repositories.resolve("catalog"));
        final String order = slashed(Examples.classes("order-adapters").getParent().getParent()) + "/";
        final String shipping = slashed(Examples.classes("events-config").getParent().getParent()) + "/";
        final String payment = slashed(Examples.classes("payment").getParent().getParent()) + "/";
        final Path workspace = folder.resolve("dddlens-workspace.yaml");
        Files.writeString(workspace, """
            version: 1
            system:
              output: target/system
              # the trees of resources also as images of both renderers, so that both can read their texts
              formats: [nomnoml, plantuml, html, svg]
              svg:
                sources: [plantuml, nomnoml]
            applications:
              - name: order
                version: 1.0.0
                analysis: de.kimmlingen.dddlens:example-order-adapters
                config: %sdddlens.yaml
                output: target/order
              - name: payment
                version: 1.0.0
                analysis: de.kimmlingen.dddlens:example-payment
                config: %sdddlens.yaml
                output: target/payment
              - name: shipping
                version: 1.0.0
                analysis: de.kimmlingen.dddlens:example-events-config
                config: %sdddlens.yaml
                output: target/shipping
            deployments:
              sources:
                - repository: repositories/shop-deploy.git
                  paths: [apps/]
              repositories:
                - from: https://git.example.com/shop/
                  to: repositories/
              environments:
                pattern: "shop-(?<stage>.+)"
                from: namespace
              # the dependency of shipping stays missing: tests stay offline
              buildDependencies: false
            documentation:
              enabled: true
              format: markdown
              directory: docs
            catalogs:
              - %s
              - %s
            """.formatted(order, payment, shipping, slashed(RESOURCES.resolve("catalog/all.yaml")),
            slashed(RESOURCES.resolve("catalog/components.yaml"))), StandardCharsets.UTF_8);
        // shipping comes with its sources on a Git host at a fixed commit, so that its pages link into them
        final ExampleArtifactResolution examples = new ExampleArtifactResolution(
            artifact -> Examples.classes(artifact.replaceFirst("^example-", "")));
        final Path shippingSources = Examples.classes("events-config").getParent().getParent();
        final ArtifactResolutionPort resolution = (analysis, classpath, settings) -> {
            final AnalysisInput input = examples.resolve(analysis, classpath, settings);
            return analysis.stream().anyMatch(coordinate -> coordinate.artifactId().equals("example-events-config"))
                ? input.withRevision(SHIPPING_COMMIT, false).withSources(SHIPPING_REPOSITORY, shippingSources)
                : input;
        };
        final WorkspaceResult result = new DddlensRunner(resolution, new ClasspathRenderers(Set.of()))
            .runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, null, null));
        // the fixtures hold a definition pointing at a missing branch, an error of the system, not of a run
        assertThat(result.applications()).as(result.toString()).noneMatch(application -> application.failed());
        system = new ObjectMapper().readTree(folder.resolve("target/system/system.json").toFile());
    }

    @Test
    @DisplayName("renders every tree of resources as an image of PlantUML and of nomnoml")
    void shouldRenderTheTreesAsImages() throws IOException {
        final Path output = folder.resolve("target/system");
        final List<String> trees;
        try (Stream<Path> files = Files.list(output)) {
            trees = files.map(file -> file.getFileName().toString())
                .filter(name -> name.startsWith("deployment-") && name.endsWith(".puml"))
                .map(name -> name.substring(0, name.length() - ".puml".length())).sorted().toList();
        }

        assertThat(trees).isNotEmpty();
        assertThat(trees).allSatisfy(tree -> {
            assertThat(output.resolve(tree + ".plantuml.svg")).isRegularFile();
            assertThat(output.resolve(tree + ".svg")).isRegularFile();
        });
        final List<String> notRendered = new ArrayList<>();
        system.path("findings").forEach(finding -> {
            if ("image-not-rendered".equals(finding.path("category").asText())) {
                notRendered.add(finding.path("message").asText());
            }
        });
        assertThat(notRendered).isEmpty();
    }

    @Test
    @DisplayName("names no local folder in findings, deliveries and catalogue, only addresses as written")
    void shouldNameNoLocalFolder() {
        final List<String> named = new ArrayList<>();
        system.path("findings").forEach(finding -> {
            final String text = (finding.path("message").asText() + " " + finding.path("subject").asText())
                .replace('\\', '/');
            if (text.contains(slashed(folder.toAbsolutePath())) || text.contains(slashed(RESOURCES))) {
                named.add(text);
            }
        });

        assertThat(named).isEmpty();
        assertThat(system.path("findings").toString()).contains("https://git.example.com/shop/charts.git");
        // the deliveries and the catalogue name the repositories as the workspace file writes them
        final String deliveries = (system.path("deployment").toString() + system.path("catalog")).replace("\\\\", "/");
        assertThat(deliveries).doesNotContain(slashed(folder.toAbsolutePath()), slashed(RESOURCES))
            .contains("\"repositories/shop-deploy.git\"", "\"reachedAs\":\"repositories/charts.git\"");
    }

    @Test
    @DisplayName("points every resource, file of values and definition at an existing place of its sources")
    void shouldPointAtTheSources() throws IOException {
        final JsonNode deployment = system.path("deployment");
        int resources = 0;
        for (final JsonNode delivery : deployment.path("deliveries")) {
            final JsonNode chart = delivery.path("chart");
            for (final JsonNode resource : delivery.path("resources")) {
                if (resource.path("template").isMissingNode() || resource.path("template").isNull()) {
                    continue;
                }
                final List<String> lines = fixture(chart.path("repository").asText(), chart.path("ref").asText(),
                    chart.path("path").asText() + "/" + resource.path("template").asText());
                final int line = resource.path("line").asInt();
                assertThat(line).as(resource.toString()).isBetween(1, lines.size());
                assertThat(lines.get(line - 1).strip()).as("line %d of %s", line, resource.path("template"))
                    .isEqualTo("kind: " + resource.path("kind").asText());
                // the manifest is shown in the detail of the resource, values of secrets only masked
                assertThat(resource.path("manifest").asText()).contains("kind: " + resource.path("kind").asText())
                    .doesNotContain("not-a-real-password");
                resources++;
            }
            for (final JsonNode values : delivery.path("values")) {
                if (values.path("exists").asBoolean()) {
                    assertThat(fixture(values.path("repository").asText(), values.path("ref").asText(),
                        values.path("path").asText())).as(values.toString()).isNotEmpty();
                }
            }
        }
        assertThat(resources).isGreaterThan(20);
        for (final JsonNode definition : deployment.path("definitions")) {
            final JsonNode origin = definition.path("origin");
            final List<String> lines = fixture(origin.path("repository").asText(), origin.path("ref").asText(),
                origin.path("file").asText());
            assertThat(origin.path("line").asInt()).as(definition.toString()).isBetween(1, lines.size());
        }
    }

    @Test
    @DisplayName("follows the name of a channel from the file of values over a configuration into the property")
    void shouldFollowTheConfigurationIntoTheChannel() {
        final List<JsonNode> queue = new ArrayList<>();
        system.path("deployment").path("properties").forEach(property -> {
            if (property.path("application").asText().equals("shipping")
                && property.path("key").asText().equals("shipments.queue")) {
                queue.add(property);
            }
        });
        assertThat(queue).as(system.path("deployment").path("properties").toString()).hasSize(1);
        assertThat(queue.getFirst().path("channels").toString()).contains("shipments");
        final JsonNode test = queue.getFirst().path("values").get(0);
        assertThat(test.path("environment").asText()).isEqualTo("test");
        assertThat(test.path("profile").asText()).isEqualTo("prod");
        assertThat(test.path("value").asText()).isEqualTo("shipments-test");
        assertThat(test.path("source").asText()).isEqualTo("CONFIGURATION");
        assertThat(test.path("variable").asText()).isEqualTo("SHIPMENTS_QUEUE");
        assertThat(test.path("holder").asText()).isEqualTo("ConfigMap/shipping queue");
        // the configuration file by its path in the sources of shipping
        assertThat(test.path("place").asText()).isEqualTo("src/main/resources/application.yaml:13");
        // the entries of the templates the value passes: the variable of the workload and the key of the ConfigMap
        assertThat(test.path("entries")).hasSize(2);
        test.path("entries").forEach(entry -> assertThat(entry.path("path").asText()).startsWith(
            "charts/shipping/templates/"));
        assertThat(test.path("origins").get(0).path("path").asText()).isEqualTo("charts/shipping/values.yaml");
        assertThat(test.path("origins").get(0).path("line").asInt()).isEqualTo(2);
        // every property the channels read gets a value where the application is delivered
        assertThat(system.path("findings").toString()).doesNotContain("DDDLENS-166");
    }

    @Test
    @DisplayName("shows the properties per environment on the page of the application with the resolved names")
    void shouldShowThePropertiesOnThePage() throws IOException {
        final String page = Files.readString(folder.resolve("docs/shipping.md"), StandardCharsets.UTF_8);

        assertThat(page).contains("## Properties per environment",
            "| `shipments.queue` | [test](../target/system/deployment-test-shipping.html) | `shipments-test` | "
                + "variable SHIPMENTS_QUEUE (ConfigMap/shipping queue) |");
        // the chart lies in a repository without a known host: its places stay text, the page names no local folder
        assertThat(page).doesNotContain("file:").doesNotContain(".dddlens/repositories");
        // a value of the configuration at no known place names only the profile
        assertThat(page).contains("| `returns` | configuration, profile prod |").doesNotContain("configuration file ,");
        // the line of the configuration file and the place in the code lead to the Git host at the analysed commit
        assertThat(page).contains("[`src/main/resources/application.yaml:13`](" + SHIPPING_REPOSITORY + "/blob/"
            + SHIPPING_COMMIT + "/src/main/resources/application.yaml#L13)");
        assertThat(page).containsPattern("\\]\\(" + SHIPPING_REPOSITORY + "/blob/" + SHIPPING_COMMIT
            + "/src/main/java/[^)]+\\.java\\)");
    }

    @Test
    @DisplayName("keeps the links of the properties per environment into the sources as in the golden file")
    void shouldLinkThePropertiesAsTheGoldenFile() throws IOException {
        final String page = Files.readString(folder.resolve("docs/shipping.md"), StandardCharsets.UTF_8);
        final int start = page.indexOf("## Properties per environment");
        assertThat(start).as(page).isNotNegative();
        final int end = page.indexOf("\n## ", start + 1);
        // the copies of the repositories of the deliveries lie in the folder of the run
        final String section = page.substring(start, end < 0 ? page.length() : end)
            .replace(folder.toUri().toString(), "${RUN}/").replace(folder.toUri().toString().replace("file:///",
                "file:/"), "${RUN}/");
        final Path golden = Path.of("src/test/resources/golden/deployment/shipping-properties.md");
        if (Boolean.getBoolean("dddlens.updateGolden")) {
            Files.createDirectories(golden.getParent());
            Files.writeString(golden, section, StandardCharsets.UTF_8);
        }
        assertThat(section).isEqualToNormalizingNewlines(Files.readString(golden, StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("follows the accesses from outside to the operations and reports open management endpoints")
    void shouldFollowTheAccessesFromOutside() {
        final List<JsonNode> reached = new ArrayList<>();
        system.path("deployment").path("reachability").forEach(reach -> {
            if (reach.path("application").asText().equals("order") && reach.path("environment").asText()
                .equals("test")) {
                reached.add(reach);
            }
        });
        final String all = system.path("deployment").path("reachability").toString();
        assertThat(reached).as(all).extracting(reach -> reach.path("path").asText())
            .contains("/orders", "/q/");
        final JsonNode orders = reached.stream().filter(reach -> reach.path("path").asText().equals("/orders"))
            .findFirst().orElseThrow();
        assertThat(orders.path("hosts").toString()).contains("shop.example.com");
        assertThat(orders.path("access").asText()).startsWith("Ingress/");
        assertThat(orders.path("management").asBoolean()).isFalse();
        assertThat(reached.stream().filter(reach -> reach.path("path").asText().equals("/q/")).findFirst()
            .orElseThrow().path("management").asBoolean()).isTrue();
        assertThat(system.path("findings").toString()).contains("DDDLENS-172");
    }

    @Test
    @DisplayName("notes the rules of network and mesh at the calls of the code and finds permissions nobody uses")
    void shouldNoteTheMeshAtTheConnections() throws IOException {
        final List<String> rules = new ArrayList<>();
        system.path("deployment").path("meshRules").forEach(rule -> rules.add(rule.path("from").asText() + " "
            + rule.path("to").asText() + " " + rule.path("environment").asText() + " " + rule.path("kind").asText()
            + " " + rule.path("text").asText() + " " + rule.path("resource").asText()));

        assertThat(rules).contains(
            "order payment prod CONNECTION 3 retries, timeout 5s VirtualService/order-prod-payment",
            "order payment prod CONNECTION mTLS ISTIO_MUTUAL DestinationRule/order-prod-payment",
            "order payment test NETWORK pods app=payment NetworkPolicy/order-test");
        assertThat(system.path("findings").toString()).contains("DDDLENS-174", "ServiceEntry/order-prod-tax")
            .doesNotContain("DDDLENS-173");
        final Path output = folder.resolve("target/system");
        assertThat(Files.readString(output.resolve("system-components.puml"), StandardCharsets.UTF_8))
            .contains("prod: 3 retries, timeout 5s");
        assertThat(Files.readString(output.resolve("index.html"), StandardCharsets.UTF_8))
            .contains("VirtualService/order-prod-payment", "NetworkPolicy/order-test");
    }

    @Test
    @DisplayName("reads the catalogue of Backstage and compares its interfaces with the code")
    void shouldReadTheCatalogue() throws IOException {
        final String catalog = system.path("catalog").toString();

        assertThat(catalog).contains("\"name\":\"order\"", "\"name\":\"shop\"", "\"name\":\"sales\"",
            "orders-api", "team-orders", "example/order");
        assertThat(Files.readString(folder.resolve("target/system/index.html"), StandardCharsets.UTF_8))
            .contains("id=\"catalog\"", "team-orders");
        // the components name their system: the boxes get its color from the catalogue, without workspace entries
        assertThat(system.path("systems").toString()).contains("\"name\":\"shop\"", "\"origin\":\"catalog\"",
            "\"color\":\"#0A47B5\"");
        assertThat(Files.readString(folder.resolve("target/system/system-context-map.puml"), StandardCharsets.UTF_8))
            .contains(";line:0A47B5", "<color:#0A47B5>**Shop**</color>");
    }

    @Test
    @DisplayName("follows a location given by the web address of a file into its repository and shows all links")
    void shouldFollowALocationByWebAddress() throws IOException {
        final List<String> missing = new ArrayList<>();
        system.path("findings").forEach(finding -> {
            if ("catalog-reference-missing".equals(finding.path("category").asText())) {
                missing.add(finding.path("subject").asText());
            }
        });
        final ExportedSystem exported = new SystemExportReaderAdapter().read(Files.readString(folder.resolve(
            "target/system/system.json"), StandardCharsets.UTF_8), "now");

        // the interface comes only from the repository of the web address
        assertThat(exported.deployment().catalog().entries()).filteredOn(entry -> entry.name().equals(
            "payments-api")).singleElement().satisfies(entry -> assertThat(entry.file()).endsWith("apis.yaml"));
        assertThat(missing).noneMatch(subject -> subject.startsWith("https://"));
        assertThat(Files.readString(folder.resolve("target/system/index.html"), StandardCharsets.UTF_8))
            .contains("<a href=\"https://docs.example.com/shop\">Shop board</a>",
                "<a href=\"https://docs.example.com/sales\">Sales handbook</a>",
                "<a href=\"https://docs.example.com/order\">Handbook</a>");
        // the system page over the page model: a column of links in the catalogue
        assertThat(Files.readString(folder.resolve("docs/index.md"), StandardCharsets.UTF_8))
            .contains("| Entry | Kind | System | Owner | File | Links |", "[Shop board](https://docs.example.com/shop)");
    }

    @Test
    @DisplayName("groups the matrix by product system and compares two environments of an application")
    void shouldGroupTheMatrixAndCompareEnvironments() throws IOException {
        final ExportedSystem exported = new SystemExportReaderAdapter().read(Files.readString(folder.resolve(
            "target/system/system.json"), StandardCharsets.UTF_8), "now");
        final EnvironmentMatrix matrix = EnvironmentMatrix.of(exported.deployment().model(),
            exported.deployment().catalog());

        assertThat(matrix.rows()).filteredOn(row -> row.application().equals("order")).singleElement()
            .satisfies(row -> assertThat(row.system()).isEqualTo("shop"));
        assertThat(DeploymentComparison.compare("order", exported.deployment().model(), "test",
            exported.deployment().model(), "prod")).extracting(DeploymentComparison.Difference::aspect)
            .contains(DeploymentComparison.Aspect.CHART);
        assertThat(new SystemDiffService().compare(exported, exported).deployment()).isEmpty();
        assertThat(Files.readString(folder.resolve("target/system/index.html"), StandardCharsets.UTF_8))
            .containsAnyOf("<th>Product system</th>", "<th>Produktsystem</th>");
    }

    /** The lines of a file of the fixtures at a state, as the run fetched it; tags lead to their branch. */
    private static List<String> fixture(final String repository, final String ref, final String path)
            throws IOException {
        final String name = repository.replaceFirst("^.*/", "").replaceFirst("\\.git$", "");
        final Path folder = RESOURCES.resolve("repositories").resolve(name);
        String branch = ref;
        final Path tags = folder.resolve("tags.txt");
        if (Files.isRegularFile(tags)) {
            for (final String line : Files.readAllLines(tags, StandardCharsets.UTF_8)) {
                final String[] parts = line.strip().split("\\s+");
                if (parts.length == 2 && parts[0].equals(ref)) {
                    branch = parts[1];
                }
            }
        }
        final Path file = folder.resolve(branch).resolve(path);
        assertThat(file).as("%s at %s", path, ref).isRegularFile();
        return Files.readAllLines(file, StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("zeigt den Schalter für das Nachladen von Unter-Charts in den Einstellungen und schreibt ihn")
    void shouldSwitchFetchingOfDependencies() throws IOException {
        final Path copy = folder.resolve("dddlens-settings.yaml");
        Files.writeString(copy, Files.readString(folder.resolve("dddlens-workspace.yaml"), StandardCharsets.UTF_8),
            StandardCharsets.UTF_8);
        final DddlensRunner runner = new DddlensRunner();
        runner.openWorkspace().execute(copy);
        final View.Settings off = runner.loadSettings().execute();

        final View.Settings on = runner.changeSettings().execute(new SettingsCommand(off.recording(), off.quickRun(),
            off.commitMessage(), off.fingerprint(), null, null, null, null, true));

        assertThat(off.buildDependencies()).isFalse();
        assertThat(on.buildDependencies()).isTrue();
        assertThat(Files.readString(copy, StandardCharsets.UTF_8)).doesNotContain("buildDependencies")
            .contains("# the dependency of shipping stays missing");
    }

    @Test
    @DisplayName("loads the module for deliveries and names its extensions")
    void shouldNameTheExtensions() throws IOException {
        final JsonNode model = new ObjectMapper().readTree(folder.resolve("target/order/model.json").toFile());
        final List<String> extensions = new ArrayList<>();
        model.path("generator").path("extensions").forEach(extension -> extensions.add(extension.path("id")
            .asText()));

        assertThat(extensions).contains("kubernetes", "helm", "argocd", "openshift", "istio");
    }

    @Test
    @DisplayName("places the applications per environment, each delivery with chart, state and resources")
    void shouldPlaceTheApplications() {
        final List<String> deliveries = new ArrayList<>();
        system.path("deployment").path("deliveries").forEach(delivery -> deliveries.add(
            delivery.path("environment").asText() + " " + delivery.path("definition").asText() + " "
                + delivery.path("chart").path("ref").asText() + " " + delivery.path("rendering").asText() + " "
                + delivery.path("applications")));

        assertThat(deliveries).doesNotHaveDuplicates().contains(
            "test order-test main RENDERED [\"order\"]",
            "prod order-prod v1.0 RENDERED [\"order\"]",
            "test shipping-test main RENDERED [\"shipping\"]");
        // the chart of shipping depends on a chart that is not at hand: rendered without it, named once
        final List<String> missing = new ArrayList<>();
        system.path("findings").forEach(finding -> {
            if ("chart-dependency-missing".equals(finding.path("category").asText())) {
                missing.add(finding.path("code").asText() + " " + finding.path("message").asText());
            }
        });
        assertThat(missing).singleElement().asString().startsWith("DDDLENS-181 The chart charts/shipping at main of ")
            .endsWith(" depends on the chart postgresql 12.1.0 from https://charts.example.com, which is not in its "
                + "folder charts/; it is rendered without it. Run helm dependency build in the folder of the chart "
                + "beforehand, then dddlens renders the dependencies along");
    }

    @Test
    @DisplayName("draws one tree per application and environment with the sources in the order Helm applies them")
    void shouldDrawTheTrees() {
        final List<String> trees = new ArrayList<>();
        system.path("deployment").path("trees").forEach(tree -> trees.add(tree.path("environment").asText() + "/"
            + tree.path("application").asText()));

        assertThat(trees).contains("test/order", "prod/order", "test/shipping");
        assertThat(folder.resolve("target/system/deployment-test-order.puml")).isRegularFile();
        final List<String> sources = new ArrayList<>();
        system.path("deployment").path("trees").forEach(tree -> {
            if ("test".equals(tree.path("environment").asText()) && "order".equals(tree.path("application").asText())) {
                tree.path("sources").forEach(card -> sources.add(card.path("kind").asText() + " "
                    + card.path("name").asText()));
            }
        });
        assertThat(sources).containsExactly("ApplicationSet order-test", "Chart order 1.2.0",
            "Values charts/order/values.yaml", "Values env/test/values-order.yaml");
    }

    @Test
    @DisplayName("reports every finding without rendering exactly once")
    void shouldReportOnce() {
        final List<String> findings = new ArrayList<>();
        system.path("findings").forEach(finding -> findings.add(finding.path("category").asText() + " "
            + finding.path("subject").asText()));

        assertThat(findings).doesNotHaveDuplicates();
        assertThat(findings).anyMatch(finding -> finding.contains("order-dev"));
    }

    @Test
    @DisplayName("links the trees from the system report and from the pages of the system and of the application")
    void shouldLinkTheTrees() throws IOException {
        final String report = Files.readString(folder.resolve("target/system/index.html"), StandardCharsets.UTF_8);
        final List<String> pages = new ArrayList<>();
        try (Stream<Path> files = Files.list(folder.resolve("docs"))) {
            for (final Path page : files.filter(file -> file.toString().endsWith(".md")).toList()) {
                if (Files.readString(page, StandardCharsets.UTF_8).contains("deployment-test-order")) {
                    pages.add(page.getFileName().toString());
                }
            }
        }

        assertThat(report).contains("href=\"deployment-test-order.html\"");
        assertThat(pages).hasSizeGreaterThanOrEqualTo(2);
    }

    private static String slashed(final Path path) {
        return path.toAbsolutePath().normalize().toString().replace('\\', '/');
    }
}
