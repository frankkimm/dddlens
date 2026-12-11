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
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * System overview of a workspace in which one application declares several bounded contexts, uses concepts of a
 * planned system and calls another application from one of its bounded contexts.
 */
@DisplayName("System overview with bounded contexts of an application")
class SystemContextsAcceptanceTest {

    private static final Set<String> OUTPUTS = Set.of(".nomnoml", ".puml", ".html", ".json");

    private static final String WORKSPACE = """
        version: 1
        applications:
          - name: shop
            analysis: com.example.examples:shop-contexts:1.0
            config: %1$s
            classification: core
          - name: payment
            analysis: com.example.examples:payment:1.0
            config: %2$s/payment/dddlens.yaml
        externalSystems:
          - name: registry
            kind: partner
            status: planned
            description: issues the identifiers of invoices
        relations:
          - from: registry
            to: shop
        """;

    private static final String CONCEPTS = """
        foreignConcepts:
          - { owner: registry, types: [domain.InvoiceId] }
          - { owner: nowhere, types: [domain.OrderLineId] }
        """;

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    @DisplayName("draws the bounded contexts in the frame of their application, anchors the call and the conceptual "
        + "dependency at the bounded context and matches the golden files")
    void shouldDrawBoundedContextsOfApplication() throws IOException {
        final WorkspaceResult result = run("system-contexts", configuration("bounded-context"));

        assertThat(result.applications()).allMatch(application -> application.failure() == null);
        final Path system = Examples.output("system-contexts").resolve("system");
        final JsonNode json = mapper.readTree(Files.readString(system.resolve("system.json"), StandardCharsets.UTF_8));
        final JsonNode shop = json.get("participants").get(2);
        assertThat(shop.get("name").asText()).isEqualTo("shop");
        assertThat(shop.get("boundedContexts")).extracting(context -> context.get("name").asText(),
            context -> context.get("classification").asText()).containsExactly(tuple("Ordering", "core"),
                tuple("Billing", "core"), tuple("Shared", "core"));
        assertThat(shop.get("contextRelations")).extracting(relation -> relation.get("downstream").asText(),
            relation -> relation.get("upstream").asText()).contains(tuple("Billing", "Ordering"),
                tuple("Billing", "Shared"));
        assertThat(json.get("interfaceRelations")).anySatisfy(relation -> {
            assertThat(relation.at("/from/participant").asText()).isEqualTo("shop");
            assertThat(relation.at("/from/context").asText()).isEqualTo("Billing");
            assertThat(relation.at("/to/participant").asText()).isEqualTo("payment");
        });
        assertThat(json.get("conceptualRelations")).singleElement().satisfies(relation -> {
            assertThat(relation.get("fromPartition").asText()).isEqualTo("Billing");
            assertThat(relation.get("to").asText()).isEqualTo("registry");
        });
        assertThat(json.get("findings")).extracting(finding -> finding.get("category").asText())
            .contains("foreign-concept-owner-unknown", "planned-system-connected");
        assertThat(Files.readString(system.resolve("system-context-map.nomnoml"), StandardCharsets.UTF_8))
            .contains("[<frame> shop |", "[<shared> Shared", "[Billing] C/S -> [Ordering]",
                "[shop] uses concepts --> [registry]", "[<planned> registry | (planned)]");
        assertThat(Files.readString(system.resolve("system-context-map.puml"), StandardCharsets.UTF_8))
            .contains("rectangle \"shop\" <<application>> as", "<<bounded context>> <<core>>", "_Billing \"D\"",
                ": uses concepts");
        GoldenFiles.assertMatches(system, "contexts/system", OUTPUTS);
    }

    @Test
    @DisplayName("keeps an application whose parts are areas one bounded context of the system")
    void shouldKeepAreasInsideTheApplication() throws IOException {
        run("system-areas", configuration("area"));

        final Path system = Examples.output("system-areas").resolve("system");
        final JsonNode shop = mapper.readTree(Files.readString(system.resolve("system.json"), StandardCharsets.UTF_8))
            .get("participants").get(2);
        assertThat(shop.get("boundedContexts")).singleElement().satisfies(context ->
            assertThat(context.get("name").asText()).isEqualTo("shop"));
        assertThat(Files.readString(system.resolve("system-context-map.nomnoml"), StandardCharsets.UTF_8))
            .doesNotContain("<frame>").contains("[shop] uses concepts --> [registry]");
        assertThat(Files.readString(Examples.output("system-areas").resolve("shop/report.md"),
            StandardCharsets.UTF_8)).contains("| Area |", "## Areas");
    }

    private static Path configuration(final String kind) throws IOException {
        final Path example = Examples.classes("shop-contexts").getParent().getParent();
        String content = Files.readString(example.resolve("dddlens.yaml"), StandardCharsets.UTF_8)
            .replace("partitionKind: bounded-context", "partitionKind: " + kind) + CONCEPTS;
        if (!"bounded-context".equals(kind)) {
            content = content.replace("contextRelations:\n  - { from: Billing, to: Ordering, kind: customer-supplier }\n",
                "");
        }
        final Path file = Examples.output("system-" + kind).resolveSibling("shop-" + kind + ".yaml");
        Files.createDirectories(file.getParent());
        return Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private static WorkspaceResult run(final String folder, final Path config) throws IOException {
        final Path directory = Examples.output(folder);
        Files.createDirectories(directory);
        final Path examples = Examples.classes("payment").getParent().getParent().getParent().toAbsolutePath()
            .normalize();
        final Path file = Files.writeString(directory.resolve("dddlens-workspace.yaml"), WORKSPACE.formatted(
            config.toAbsolutePath().toString().replace('\\', '/'), examples.toString().replace('\\', '/')),
            StandardCharsets.UTF_8);
        return new DddlensRunner(ExampleArtifactResolution.examples()).runWorkspace()
            .execute(new RunWorkspaceCommand(file, null, null, null));
    }
}
