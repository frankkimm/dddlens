package de.kimmlingen.dddlens.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.adapter.out.maven.MimaArtifactResolutionAdapter;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.api.ApiFinding;
import de.kimmlingen.dddlens.domain.api.ApiMatch;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The web UI of dddlens as frontend of the self description: its calls reach the operations of the specification of
 * the interface of the web UI and the routes of the Javalin server.
 */
@DisplayName("The web UI of dddlens as frontend")
class SelfFrontendAcceptanceTest {

    private static final Path ROOT = SelfDescription.ROOT;
    private static final Path WORK = Path.of("target/acceptance/self-frontend").toAbsolutePath();

    private static AnalysedFrontend web;
    private static String system;
    private static String report;

    @BeforeAll
    static void run() throws IOException {
        Files.createDirectories(WORK);
        final StringBuilder analysis = new StringBuilder("    analysis:\n");
        SelfDescription.MODULES.forEach(module -> analysis.append("      - de.kimmlingen.dddlens:")
            .append(module).append('\n'));
        final Path workspace = WORK.resolve("dddlens-workspace.yaml");
        Files.writeString(workspace, """
            version: 1
            applications:
              - name: dddlens
                source: classes
                output: out
                directory: %s
                config: %s
            """.formatted(slashes(ROOT), slashes(ROOT.resolve("src/dddlens/dddlens.yaml"))) + analysis + """
            frontends:
              - name: dddlens-web
                directory: %s
                apis:
                  - %s
                prefixes:
                  - { prefix: /api, application: dddlens }
            """.formatted(slashes(ROOT.resolve("dddlens-ui/src/main/web-app")),
                slashes(ROOT.resolve("dddlens-ui/src/main/openapi/dddlens-ui-api.yaml"))), StandardCharsets.UTF_8);
        final WorkspaceResult result = new DddlensRunner(new MimaArtifactResolutionAdapter(),
            new PlaceholderRenderers()).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, RunOptions.DEFAULT, null));
        assertThat(result.frontends()).hasSize(1);
        web = result.frontends().getFirst();
        system = Files.readString(result.system().output().resolve("system.json"), StandardCharsets.UTF_8);
        report = Files.readString(result.system().report(), StandardCharsets.UTF_8);
        Files.writeString(WORK.resolve("match.txt"), describe(web), StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("reports the web UI with its routes and the findings of the match")
    void shouldReportTheFrontend() {
        assertThat(report).contains("<h3>dddlens-web</h3>")
            .containsPattern("[0-9]+ routes, [0-9]+ calls of interfaces, [0-9]+ of them matched with an operation")
            .contains("dddlens web UI → dddlens")
            .contains("<td>/app/:app/rules</td><td>ConfigurationPage</td>")
            .contains("<td>unused-operation</td><td>getFile</td>");
    }

    @Test
    @DisplayName("puts the web UI into the system with relationships to the server and exports its operations")
    void shouldPutTheFrontendIntoTheSystem() throws IOException {
        final JsonNode export = new ObjectMapper().readTree(system);

        assertThat(export.path("participants").findValuesAsText("name")).contains("dddlens", "dddlens-web");
        assertThat(export.path("interfaceRelations")).filteredOn(relation -> "dddlens-web".equals(relation
            .path("from").path("participant").asText())).extracting(relation -> relation.path("to")
                .path("interface").asText())
            .contains("de.kimmlingen.dddlens.adapter.in.web.QueryController",
                "de.kimmlingen.dddlens.adapter.in.web.CommandController");
        assertThat(export.path("operations")).singleElement().satisfies(frontend -> {
            assertThat(frontend.path("frontend").asText()).isEqualTo("dddlens-web");
            assertThat(frontend.path("operations")).anySatisfy(operation -> {
                assertThat(operation.path("operationId").asText()).isEqualTo("getConfiguration");
                assertThat(operation.path("callers").findValuesAsText("member")).contains("configuration");
            });
        });
    }

    @Test
    @DisplayName("reads the web UI and gives the specification of its interface to dddlens")
    void shouldReadFrontendAndSpecification() {
        assertThat(web.problems()).isEmpty();
        assertThat(web.read()).isTrue();
        assertThat(web.specifications()).containsOnlyKeys("dddlens");
    }

    @Test
    @DisplayName("matches every resolved call of the web UI with an operation and a route of the server")
    void shouldMatchCallsWithOperationsAndRoutes() {
        final List<ApiMatch.CallTarget> calls = web.match().calls();

        assertThat(calls).isNotEmpty().allSatisfy(target -> {
            assertThat(target.operation()).as("operation of " + target.call()).isNotNull();
            assertThat(target.endpoint()).as("route of " + target.call()).isNotNull();
        });
        assertThat(calls).anySatisfy(target -> {
            assertThat(target.call().member()).isEqualTo("configuration");
            assertThat(target.endpoint().adapterName()).isEqualTo("QueryController");
        });
    }

    @Test
    @DisplayName("finds only the operation the web UI reaches by a link instead of a request")
    void shouldFindOnlyTheLinkedOperation() {
        assertThat(web.match().findings()).extracting(finding -> finding.kind() + " " + finding.element())
            .as("the web UI links to files with fileUrl() and sends no request for them")
            .containsExactly("UNUSED_OPERATION getFile");
    }

    private static String describe(final AnalysedFrontend frontend) {
        final List<String> lines = new ArrayList<>(frontend.problems());
        for (final ApiMatch.CallTarget target : frontend.match().calls()) {
            lines.add(target.call().owner() + "." + target.call().member() + " " + target.call().verb() + " "
                + target.call().path() + " -> " + (target.operation() == null ? "-" : target.operation().id())
                + " -> " + (target.endpoint() == null ? "-" : target.endpoint().adapterName() + "."
                    + target.endpoint().method()));
        }
        for (final ApiFinding finding : frontend.match().findings()) {
            lines.add(finding.kind() + " " + finding.element() + " " + finding.reason());
        }
        return String.join("\n", lines) + "\n";
    }

    private static String slashes(final Path path) {
        return path.toString().replace('\\', '/');
    }
}
