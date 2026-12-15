package de.kimmlingen.dddlens.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.ViewQuery;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The specifications of HTTP operations as contracts of the system at the example {@code system-contracts}: who
 * offers them, who uses them, named or found in the code, and where the code deviates from them.
 */
@DisplayName("Specifications of HTTP operations as contracts of the system")
class SystemContractsAcceptanceTest {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"))
        .toAbsolutePath().normalize();

    private static final Set<String> OUTPUTS = Set.of(".nomnoml", ".puml", ".html", ".json", ".md");

    private static final String APPLICATIONS = """
          - name: order-adapters
            analysis: com.example.examples:order-adapters:1.0
            config: %1$s/order-adapters/dddlens.yaml
            output: order-adapters
            apis:
              - %2$s/specs/orders-api.yaml
            consumesApis:
              - %2$s/specs/payment-api.yaml
          - name: payment
            analysis: com.example.examples:payment:1.0
            config: %1$s/payment/dddlens.yaml
            output: payment
            apis:
              - %2$s/specs/payment-api.yaml
            consumesApis:
              - %2$s/specs/bank-api.yaml
          - name: invoicing
            analysis: com.example.examples:process-client:1.0
            config: %1$s/process-client/dddlens.yaml
            output: invoicing
            consumesApis:
              - %2$s/specs/ledger-api.yaml
              - %2$s/specs/archive-api.yaml
          - name: ledger
            analysis: com.example.examples:contracts-ledger:1.0
            config: %1$s/contracts-ledger/dddlens.yaml
            output: ledger
        """;

    private static final String REST = """
        frontends:
          - name: shop-web
            directory: %1$s/shop-web
            apis:
              - %1$s/shop-web/api/orders-api.yaml
              - %1$s/shop-web/api/payment-api.yaml
            prefixes:
              - { prefix: /api/orders-service, application: order-adapters, rewrite: "" }
              - { prefix: /api/payment-service, application: payment, rewrite: "" }
        externalSystems:
          - name: bank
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
        folder = Examples.output("system-contracts");
        Files.createDirectories(folder);
        // relative to the workspace, so that the outputs compared with the golden files name no folder of a machine
        final String examples = folder.toAbsolutePath().normalize().relativize(EXAMPLES).toString().replace('\\',
            '/');
        final String contracts = examples + "/system-contracts";
        final Path workspace = Files.writeString(folder.resolve("dddlens-workspace.yaml"), "version: 1\n"
            + "system:\n  output: system\napplications:\n" + APPLICATIONS.formatted(examples, contracts)
            + "    apis:\n      - " + contracts + "/specs/ledger-api.yaml\n      - " + contracts
            + "/specs/reports-api.yaml\n" + REST.formatted(examples), StandardCharsets.UTF_8);
        runner = new DddlensRunner(ExampleArtifactResolution.examples());
        final WorkspaceResult result = runner.runWorkspace().execute(new RunWorkspaceCommand(workspace, null, null,
            null));
        assertThat(result.applications()).noneMatch(application -> application.failed());
        assertThat(result.system().failure()).isNull();
        runner.openWorkspace().execute(workspace);
        system = new ObjectMapper().readTree(folder.resolve("system/system.json").toFile());
        // every picture is rendered, nothing else is an error either
        assertThat(system.path("findings").findValuesAsText("severity")).doesNotContain("error");
    }

    private static JsonNode contract(final JsonNode root, final String name) {
        for (final JsonNode contract : root.path("apiContracts")) {
            if (contract.path("name").asText().equals(name)) {
                return contract;
            }
        }
        throw new AssertionError("no contract " + name + " in " + root.path("apiContracts"));
    }

    private static List<String> texts(final JsonNode nodes, final String field) {
        final List<String> result = new ArrayList<>();
        nodes.forEach(node -> result.add(node.path(field).asText()));
        return result;
    }

    private static List<String> findings(final JsonNode root, final String code) {
        final List<String> result = new ArrayList<>();
        root.path("findings").forEach(finding -> {
            if (finding.toString().contains(code)) {
                result.add(finding.path("message").asText());
            }
        });
        return result;
    }

    @Test
    @DisplayName("finds the providers of the specifications under apis, with and without the base path of the server")
    void shouldFindProviders() {
        final JsonNode orders = contract(system, "Orders API");
        assertThat(texts(orders.path("providers"), "application")).containsExactly("order-adapters");
        assertThat(orders.path("providers").get(0).path("declared").asBoolean()).isTrue();
        assertThat(orders.path("base").asText()).isEqualTo("/api");
        assertThat(texts(orders.path("providers").get(0).path("operations"), "stage")).contains("withoutServerBase");
        assertThat(texts(contract(system, "Ledger API").path("providers"), "application")).containsExactly("ledger");
        assertThat(contract(system, "Bank API").path("providers")).isEmpty();
    }

    @Test
    @DisplayName("finds the users in the code, in a step of a process and in the web shop, and marks the named ones")
    void shouldFindUsers() {
        final JsonNode payment = contract(system, "Payment API");
        assertThat(payment.path("users").toString()).contains("\"participant\":\"order-adapters\"",
            "\"declared\":true", "\"participant\":\"shop-web\"");
        final JsonNode ledger = contract(system, "Ledger API");
        assertThat(ledger.path("users").toString()).contains("\"participant\":\"invoicing\"", "\"processStep\"",
            "LedgerClient");
        final JsonNode bank = contract(system, "Bank API");
        assertThat(bank.path("users").toString()).contains("\"participant\":\"payment\"", "BankRestClient",
            "\"declared\":true");
        final JsonNode archive = contract(system, "Archive API");
        assertThat(archive.path("users").toString()).contains("\"participant\":\"invoicing\"", "\"declaration\"");
        assertThat(texts(contract(system, "Orders API").path("origins"), "type")).contains("frontend", "workspace");
    }

    @Test
    @DisplayName("reports the deviations of the code from the specifications with their codes")
    void shouldReportDeviations() {
        assertThat(findings(system, "DDDLENS-184")).anySatisfy(message -> assertThat(message).contains("order-adapters",
            "Orders API").contains("GET /api/orders"));
        assertThat(findings(system, "DDDLENS-185")).anySatisfy(message -> assertThat(message).contains("ledger",
            "GET /bookings"));
        assertThat(findings(system, "DDDLENS-186")).anySatisfy(message -> assertThat(message).contains(
            "Reports API"));
        assertThat(findings(system, "DDDLENS-187")).anySatisfy(message -> assertThat(message).contains("Bank API"));
        assertThat(findings(system, "DDDLENS-191")).singleElement().satisfies(message -> assertThat(message)
            .contains("invoicing", "Archive API"));
        assertThat(findings(system, "DDDLENS-186")).noneSatisfy(message -> assertThat(message).contains(
            "Archive API"));
        assertThat(system.toString()).doesNotContain("DDDLENS-182");
    }

    @Test
    @DisplayName("shows the contracts on the page of the system, in the report and in the web UI with their links")
    void shouldShowContracts() throws IOException {
        final String page = Files.readString(folder.resolve("system/index.html"), StandardCharsets.UTF_8);
        // the contracts are shown by the system page of the page model, the web UI and the export (decision A19)
        assertThat(page).doesNotContain("Interface specifications");

        final View.Specification ledger = (View.Specification) runner.loadView().execute(
            new ViewQuery.Specification("Ledger API"));
        assertThat(ledger.providers()).extracting(row -> row.application().id()).containsExactly("ledger");
        assertThat(ledger.users()).extracting(View.ContractUserRow::via).contains("client", "processStep");
        assertThat(ledger.deviations()).extracting(View.ContractDeviationRow::kind)
            .contains("endpointWithoutContract");
        assertThat(ledger.operations()).extracting(row -> row.ref().label()).containsExactly("book");
        assertThat(ledger.operations().getFirst().endpoint()).isNotNull();
        final View.Specification archive = (View.Specification) runner.loadView().execute(
            new ViewQuery.Specification("Archive API"));
        assertThat(archive.users()).singleElement().satisfies(user -> {
            assertThat(user.declared()).isTrue();
            assertThat(user.via()).isEqualTo("declaration");
        });

        final View.System overview = (View.System) runner.loadView().execute(new ViewQuery.System());
        assertThat(overview.specifications()).extracting(row -> row.ref().id()).contains("Orders API",
            "Payment API", "Ledger API", "Reports API", "Bank API", "Archive API");
        assertThat(overview.relations()).filteredOn(row -> row.specification() != null)
            .extracting(row -> row.from().id() + " -> " + row.specification().id())
            .contains("order-adapters -> Payment API", "invoicing -> Ledger API");

        final View.Search search = (View.Search) runner.loadView().execute(new ViewQuery.Search("monthlyReport"));
        assertThat(search.groups()).flatExtracting(View.SearchGroup::hits).extracting(hit -> hit.ref().kind())
            .contains(ElementRef.Kind.OPERATION);
        GoldenFiles.assertMatches(folder.resolve("system"), "system-contracts", OUTPUTS);
    }

    @Test
    @DisplayName("takes the specifications of the ledger from the software catalogue")
    void shouldTakeSpecificationsFromTheCatalogue() throws IOException {
        final Path catalogFolder = Examples.output("system-contracts-catalog");
        Files.createDirectories(catalogFolder);
        final String examples = EXAMPLES.toString().replace('\\', '/');
        final String contracts = examples + "/system-contracts";
        final Path workspace = Files.writeString(catalogFolder.resolve("dddlens-workspace.yaml"), "version: 1\n"
            + "catalogs:\n  - " + contracts + "/catalog/catalog-info.yaml\nsystem:\n  output: system\n"
            + "applications:\n" + APPLICATIONS.formatted(examples, contracts) + REST.formatted(examples),
            StandardCharsets.UTF_8);

        final WorkspaceResult result = new DddlensRunner(ExampleArtifactResolution.examples()).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, null, null));

        assertThat(result.system().failure()).isNull();
        final JsonNode root = new ObjectMapper().readTree(catalogFolder.resolve("system/system.json").toFile());
        final JsonNode ledger = contract(root, "Ledger API");
        assertThat(ledger.path("origins").toString()).contains("\"catalog\"", "ledger-api", "\"consumed\"");
        assertThat(ledger.path("providers").get(0).path("declared").asBoolean()).isTrue();
        assertThat(texts(ledger.path("providers"), "application")).containsExactly("ledger");
        assertThat(contract(root, "Reports API").path("origins").toString()).contains("reports-api");
        assertThat(root.path("apiContracts").toString()).doesNotContain("draft-api");
    }

    @Test
    @DisplayName("takes the operations of clients without their generated interfaces from the specification")
    void shouldCompleteClientsFromTheSpecification() throws IOException {
        final Path sourcesFolder = Examples.output("system-contracts-sources");
        final Path project = sourcesFolder.resolve("projects/order-adapters");
        copy(EXAMPLES.resolve("order-adapters"), project);
        Files.copy(EXAMPLES.resolve("pom.xml"), sourcesFolder.resolve("projects/pom.xml"),
            StandardCopyOption.REPLACE_EXISTING);
        // what the build would generate from the specifications: the interface of the client is missing
        Files.delete(project.resolve("src/main/java/com/example/shop/client/payment/PaymentApi.java"));
        final String examples = EXAMPLES.toString().replace('\\', '/');
        final String contracts = examples + "/system-contracts";
        final Path workspace = Files.writeString(sourcesFolder.resolve("dddlens-workspace.yaml"), """
            version: 1
            system:
              output: system
            applications:
              - name: order-adapters
                directory: projects/order-adapters
                config: projects/order-adapters/dddlens.yaml
                source: sources
                output: order-adapters
                consumesApis:
                  - %2$s/specs/payment-api.yaml
              - name: payment
                analysis: com.example.examples:payment:1.0
                config: %1$s/payment/dddlens.yaml
                output: payment
                apis:
                  - %2$s/specs/payment-api.yaml
            """.formatted(examples, contracts), StandardCharsets.UTF_8);

        final WorkspaceResult result = new DddlensRunner(ExampleArtifactResolution.examples()).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, null, null));

        assertThat(result.system().failure()).isNull();
        final JsonNode root = new ObjectMapper().readTree(sourcesFolder.resolve("system/system.json").toFile());
        final JsonNode payment = contract(root, "Payment API");
        assertThat(payment.path("users").toString()).contains("\"participant\":\"order-adapters\"",
            "\"declared\":true").doesNotContain("\"declaration\"");
        assertThat(root.path("findings").toString()).contains("its operations are taken from the specification"
            + " Payment API").doesNotContain("DDDLENS-191");
        // the same relation as with the generated interface: the path of the client without the path of the server
        assertThat(root.path("participants").get(0).path("clients").toString()).contains("\"path\":\"/payments\"");
        assertThat(root.path("interfaceRelations").toString()).contains("PaymentRestClient\"},\"to\":{\"participant\":\"payment\"", "\"type\":\"derived\"");
    }

    private static void copy(final Path from, final Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (final Path file : files.filter(Files::isRegularFile)
                .filter(file -> !from.relativize(file).toString().replace('\\', '/').startsWith("target/")).toList()) {
                final Path target = to.resolve(from.relativize(file).toString());
                Files.createDirectories(target.getParent());
                Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }
}
