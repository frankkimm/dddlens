package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.SystemResult.SystemOutcome;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Makes the system overview of the example system: {@code order-adapters} calls {@code payment} through a client
 * that dddlens matches by HTTP method and path; {@code payment} calls a bank, and a web shop calls the orders, both
 * declared in the workspace file.
 */
@Tag("slow")
@DisplayName("System overview of the example system")
class SystemOverviewAcceptanceTest {

    private static final Set<String> OUTPUTS = Set.of(".nomnoml", ".puml", ".html", ".json");

    private static final String APPLICATIONS = """
          - name: order-adapters
            analysis: com.example.examples:order-adapters:1.0
            config: %1$s/order-adapters/dddlens.yaml
            classification: core
          - name: payment
            analysis: com.example.examples:payment:1.0
            config: %1$s/payment/dddlens.yaml
            classification: supporting
        """;

    private static final String DECLARATIONS = """
        externalSystems:
          - name: shop-frontend
            kind: frontend
            description: Web shop of the customers
          - name: bank
            kind: partner
        relations:
          - from: shop-frontend
            to: order-adapters
            interface: OrdersApi
          - from: payment
            client: BankRestClient
            to: bank
            kind: conformist
        """;

    @Test
    @DisplayName("derives the call of the payment service, adds the declared systems and matches the golden files")
    void shouldMatchGoldenFiles() throws IOException {
        final WorkspaceResult result = run("system", "version: 1\napplications:\n" + APPLICATIONS + DECLARATIONS);

        assertThat(result.successful()).isTrue();
        assertThat(result.system().outcome()).isEqualTo(SystemOutcome.SUCCESSFUL);
        final Path output = Examples.output("system").resolve("system");
        assertThat(Files.readString(output.resolve("system.json"), StandardCharsets.UTF_8))
            .contains("\"type\": \"derived\"", "\"kind\": \"anticorruption-layer\"", "\"kindOrigin\": \"suggested\"",
                "\"kind\": \"conformist\"", "\"kindOrigin\": \"declared\"");
        assertThat(Files.readString(result.index(), StandardCharsets.UTF_8))
            .contains("<p>System: successful <a href=\"system/index.html\">system overview</a></p>");
        // the pages of an application lead to the overview of its system
        final Path payment = Examples.output("system").resolve("payment");
        assertThat(Files.readString(payment.resolve("index.html"), StandardCharsets.UTF_8))
            .contains("<a href=\"../system/index.html\">System overview</a>");
        assertThat(Files.readString(payment.resolve("architecture.html"), StandardCharsets.UTF_8))
            .contains("href=\"../system/index.html\"");
        GoldenFiles.assertMatches(output, "system", OUTPUTS);
    }

    @Test
    @DisplayName("renders the images of the system diagrams and their page, linked from the entry page")
    void shouldRenderTheImagesOfTheSystem() throws IOException {
        final Path workspace = write("system-images", """
            version: 1
            system:
              formats: [plantuml, svg]
              svg:
                sources: [plantuml, nomnoml]
                isolation: in-process
              page:
                source: nomnoml
            applications:
            """ + APPLICATIONS + DECLARATIONS);

        final WorkspaceResult result = new DddlensRunner(ExampleArtifactResolution.examples(),
            new ClasspathRenderers(Set.of())).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, null, null));

        assertThat(result.system().outcome()).isEqualTo(SystemOutcome.SUCCESSFUL);
        final Path output = Examples.output("system-images").resolve("system");
        assertThat(output.resolve("system-components.plantuml.svg")).exists();
        assertThat(output.resolve("system-context-map.svg")).exists();
        assertThat(output.resolve("system-components.nomnoml")).doesNotExist();
        assertThat(Files.readString(result.index(), StandardCharsets.UTF_8))
            .contains("<a href=\"system/index.html\">system overview</a>").doesNotContain("system/diagrams.md");
        GoldenFiles.assertMatches(output, "system-images", Set.of(".md", ".svg"));
    }

    @Test
    @DisplayName("gives the same overview for another order of the applications")
    void shouldBeDeterministic() throws IOException {
        run("system-1", "version: 1\napplications:\n" + APPLICATIONS + DECLARATIONS);
        final String[] lines = APPLICATIONS.split("\n");
        final String reversed = String.join("\n", lines[4], lines[5], lines[6], lines[7], lines[0], lines[1], lines[2],
            lines[3]) + "\n";
        run("system-2", "version: 1\napplications:\n" + reversed + DECLARATIONS);

        GoldenFiles.assertSameContent(Examples.output("system-1").resolve("system"),
            Examples.output("system-2").resolve("system"), OUTPUTS);
    }

    @Test
    @DisplayName("reports the bank client as finding without declaration and fails in strict mode")
    void shouldReportUnmatchedClient() throws IOException {
        final WorkspaceResult lenient = run("system-open", "version: 1\napplications:\n" + APPLICATIONS);
        assertThat(lenient.system().outcome()).isEqualTo(SystemOutcome.WITH_FINDINGS);
        assertThat(Files.readString(lenient.system().report(), StandardCharsets.UTF_8))
            .contains("unmatched-client", "BankRestClient");

        final WorkspaceResult strict = run("system-strict", "version: 1\nsystem:\n  strict: true\napplications:\n"
            + APPLICATIONS);
        assertThat(strict.system().outcome()).isEqualTo(SystemOutcome.FAILED);
        assertThat(strict.successful()).isFalse();
    }

    @Test
    @DisplayName("stops the overview on a declaration with an unknown client and keeps the outputs of the applications")
    void shouldStopOnUnknownClient() throws IOException {
        final WorkspaceResult result = run("system-typo", "version: 1\napplications:\n" + APPLICATIONS
            + DECLARATIONS.replace("client: BankRestClient", "client: BankRestClent"));

        assertThat(result.system().outcome()).isEqualTo(SystemOutcome.FAILED);
        assertThat(result.system().failure()).startsWith("DDDLENS-007").contains("BankRestClent", "line 21");
        assertThat(Examples.output("system-typo").resolve("payment/index.html")).exists();
        assertThat(Examples.output("system-typo").resolve("system/index.html")).doesNotExist();
        assertThat(Files.readString(Examples.output("system-typo").resolve("payment/index.html"),
            StandardCharsets.UTF_8)).doesNotContain("system/index.html");
        assertThat(Files.readString(Examples.output("system-typo").resolve("payment/architecture.html"),
            StandardCharsets.UTF_8)).doesNotContain("system/index.html");
    }

    @Test
    @DisplayName("makes no overview when only selected applications run")
    void shouldSkipOverviewForSelection() throws IOException {
        final Path workspace = write("system-selection", "version: 1\napplications:\n" + APPLICATIONS);

        final WorkspaceResult result = new DddlensRunner(ExampleArtifactResolution.examples()).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, Set.of("payment"), null, null));

        assertThat(result.system().outcome()).isEqualTo(SystemOutcome.SKIPPED);
        assertThat(workspace.getParent().resolve("system")).doesNotExist();
        assertThat(Files.readString(result.index(), StandardCharsets.UTF_8))
            .contains("System: not made in this run (selected applications only)");
    }

    private static WorkspaceResult run(final String folder, final String content) throws IOException {
        return new DddlensRunner(ExampleArtifactResolution.examples()).runWorkspace()
            .execute(new RunWorkspaceCommand(write(folder, content), null, null, null));
    }

    private static Path write(final String folder, final String content) throws IOException {
        final Path directory = Examples.output(folder);
        if (Files.isDirectory(directory.resolve("system"))) {
            try (Stream<Path> files = Files.walk(directory.resolve("system"))) {
                files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
            }
        }
        Files.createDirectories(directory);
        return Files.writeString(directory.resolve("dddlens-workspace.yaml"),
            content.formatted(examples().toString().replace('\\', '/')), StandardCharsets.UTF_8);
    }

    private static Path examples() {
        return Examples.classes("payment").getParent().getParent().getParent().toAbsolutePath().normalize();
    }
}
