package de.kimmlingen.dddlens.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * REST clients outside outbound adapters: the branch of a library in layers ({@code library-layered-clients}) calls
 * the stock of the central library ({@code library-stock}) from its service with a MicroProfile REST client, whose
 * operations come from the interface it extends, and with a Spring {@code RestClient}; its client of the reviews has
 * no provider in the workspace.
 */
@DisplayName("REST clients outside outbound adapters")
class LayeredClientsAcceptanceTest {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"))
        .toAbsolutePath().normalize();

    private static final Set<String> OUTPUTS = Set.of(".nomnoml", ".puml", ".html", ".json");

    @Test
    @DisplayName("connects the clients of a layered application with the provider and names the partner of the other")
    void shouldConnectClientsOutsideAdapters() throws IOException {
        final Path folder = Examples.output("layered-clients");
        Files.createDirectories(folder);
        final Path workspace = Files.writeString(folder.resolve("dddlens-workspace.yaml"), """
            version: 1
            system:
              output: system
            applications:
              - name: library-branch
                analysis: com.example.examples:library-layered-clients:1.0
                config: %1$s/library-layered-clients/dddlens.yaml
                output: library-branch
              - name: library-stock
                analysis: com.example.examples:library-stock:1.0
                config: %1$s/library-stock/dddlens.yaml
                output: library-stock
            """.formatted(EXAMPLES.toString().replace('\\', '/')), StandardCharsets.UTF_8);

        final WorkspaceResult result = new DddlensRunner(ExampleArtifactResolution.examples()).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, null, null));

        assertThat(result.applications()).noneMatch(application -> application.failed());
        assertThat(result.system().failure()).isNull();
        final Path output = folder.resolve("system");
        final JsonNode system = new ObjectMapper().readTree(output.resolve("system.json").toFile());
        assertThat(relations(system)).containsExactlyInAnyOrder(
            "library-branch com.example.branch.client.StockClient -> library-stock"
                + " com.example.stock.web.StockController GET /stock/{isbn}",
            "library-branch com.example.branch.service.ShelfService -> library-stock"
                + " com.example.stock.web.StockController POST /stock/{isbn}/reservations");
        final String findings = system.path("findings").toString();
        assertThat(findings).contains("ReviewsClient (partner system reviews in the configuration) matches no"
            + " interface in the workspace").doesNotContain("StockClient matches no interface");
        assertThat(Files.readString(output.resolve("system-context-map.nomnoml"), StandardCharsets.UTF_8))
            .contains("[library-branch] D -> U [library-stock]");
        assertThat(Files.readString(output.resolve("index.html"), StandardCharsets.UTF_8))
            .contains("partner system reviews in the configuration");
        GoldenFiles.assertMatches(output, "layered-clients", OUTPUTS);
    }

    /** The derived relations as {@code from client -> to interface METHOD path}, one per matched operation. */
    private static List<String> relations(final JsonNode system) {
        final List<String> result = new ArrayList<>();
        for (final JsonNode relation : system.path("interfaceRelations")) {
            for (final JsonNode match : relation.path("source").path("matches")) {
                result.add(relation.path("from").path("participant").asText() + " "
                    + relation.path("from").path("client").asText() + " -> "
                    + relation.path("to").path("participant").asText() + " "
                    + relation.path("to").path("interface").asText() + " " + match.path("method").asText() + " "
                    + match.path("path").asText());
            }
        }
        return result;
    }
}
