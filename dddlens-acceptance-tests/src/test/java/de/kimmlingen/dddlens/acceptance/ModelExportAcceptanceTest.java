package de.kimmlingen.dddlens.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import de.kimmlingen.dddlens.bootstrap.DddlensRequest;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every run writes the architecture model as machine-readable export next to the assignment report.
 */
@DisplayName("Model export")
class ModelExportAcceptanceTest {

    private static final Set<String> JSON = Set.of(".json");

    private final ObjectMapper mapper = new ObjectMapper();

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"order-markers", "order-yaml", "order-mixed", "order-application-only",
        "order-adapters", "order-conflicts"})
    @DisplayName("matches the golden file and names the same roles as the report")
    void shouldExportModelOfExample(final String example) throws IOException {
        final String name = "export-" + example;

        final GenerationResult result = Examples.run(example, name, false);

        final Path export = Examples.output(name).resolve("model.json");
        assertThat(result.files()).contains(export);
        final JsonNode document = mapper.readTree(Files.readString(export, StandardCharsets.UTF_8));
        assertThat(document.get("formatVersion").asInt()).isEqualTo(1);
        assertThat(document.get("language").asText()).isEqualTo("en");
        assertReportNamesSameRoles(document, Files.readString(result.report(), StandardCharsets.UTF_8));
        assertThat(document.get("findings")).hasSameSizeAs(result.findings());
        GoldenFiles.assertMatches(Examples.output(name), "model-export/" + example, JSON);
    }

    @Test
    @DisplayName("is byte-identical in two runs")
    void shouldBeDeterministic() throws IOException {
        Examples.run("order-adapters", "export-determinism-1", false);
        Examples.run("order-adapters", "export-determinism-2", false);

        GoldenFiles.assertSameContent(Examples.output("export-determinism-1"),
            Examples.output("export-determinism-2"), JSON);
        assertThat(Files.readString(Examples.output("export-determinism-1").resolve("model.json")))
            .doesNotContain(Examples.output("export-determinism-1").toAbsolutePath().getParent().toString())
            .doesNotContain("\r");
    }

    @Test
    @DisplayName("uses the German file name and German finding messages in the legacy naming scheme")
    void shouldFollowNamingSchemeAndLanguage() throws IOException {
        Examples.run("order-adapters", "dddlens-de.yaml", "export-legacy", false);

        final Path output = Examples.output("export-legacy");
        assertThat(output.resolve("model.json")).doesNotExist();
        assertThat(mapper.readTree(Files.readString(output.resolve("modell.json"), StandardCharsets.UTF_8))
            .get("language").asText()).isEqualTo("de");
    }

    @Test
    @DisplayName("writes no export and removes an earlier one when the export is switched off")
    void shouldRemoveExportWhenSwitchedOff() throws IOException {
        final Path output = Examples.output("export-off");
        Examples.run("order-application-only", "export-off", false);
        assertThat(output.resolve("model.json")).exists();
        final Path example = Examples.classes("order-application-only").getParent().getParent();
        final Path config = output.resolveSibling("export-off.yaml");
        final String configuration = Files.readString(example.resolve("dddlens.yaml"), StandardCharsets.UTF_8);
        assertThat(configuration).as("the example has an output section").contains("\noutput:\n");
        Files.writeString(config, configuration.replace("\noutput:\n", "\noutput:\n  modelExport: false\n"),
            StandardCharsets.UTF_8);

        final GenerationResult result = new DddlensRunner().run(new DddlensRequest(config,
            List.of(Examples.classes("order-application-only")), Examples.classpath(), output, false));

        assertThat(output.resolve("model.json")).doesNotExist();
        assertThat(result.files()).noneMatch(file -> file.toString().endsWith(".json"));
        assertThat(result.report()).exists();
    }

    @Test
    @DisplayName("is written also when the model has errors")
    void shouldExportModelWithErrors() throws IOException {
        final GenerationResult result = Examples.run("order-conflicts", "export-strict", true);

        assertThat(result.successful()).isFalse();
        final JsonNode findings = mapper.readTree(Files.readString(
            Examples.output("export-strict").resolve("model.json"), StandardCharsets.UTF_8)).get("findings");
        assertThat(findings.findValuesAsText("severity")).contains("ERROR");
    }

    @Test
    @DisplayName("names the adapters, interfaces and tables shown in the adapter diagrams, only with adapters")
    void shouldExportAdaptersOfTheDiagrams() throws IOException {
        Examples.run("order-adapters", "export-adapters", false);
        Examples.run("order-yaml", "export-no-adapters", false);

        final Path output = Examples.output("export-adapters");
        final JsonNode adapters = mapper.readTree(Files.readString(output.resolve("model.json"),
            StandardCharsets.UTF_8)).get("adapters");
        final String inbound = Files.readString(output.resolve("adapter-in/adapter-in-overview.nomnoml"));
        final String outbound = Files.readString(output.resolve("adapter-out/adapter-out-overview.nomnoml"));
        assertThat(adapters.get("inbound")).isNotEmpty().allSatisfy(adapter -> {
            assertThat(inbound).contains(simpleName(adapter.get("type")) + " <<Controller>>");
            adapter.get("apis").forEach(api -> assertThat(inbound).contains(simpleName(api.get("type")) + " <<Api>>"));
            adapter.get("services").forEach(service -> assertThat(inbound).contains(simpleName(service) + " <<"));
        });
        assertThat(adapters.get("outbound")).isNotEmpty().allSatisfy(adapter -> {
            assertThat(outbound).contains(simpleName(adapter.get("type")) + " <<Adapter>>");
            adapter.get("ports").forEach(port -> assertThat(outbound).contains(simpleName(port) + " <<"));
        });
        final String detail = Files.readString(output.resolve("adapter-out/adapter-out-Orders.nomnoml"));
        assertThat(adapters.get("persistence").get("entities")).isNotEmpty()
            .allSatisfy(entity -> assertThat(detail).contains(simpleName(entity.get("type")) + " <<JpaEntity>>"));
        assertThat(adapters.get("persistence").get("foreignKeys")).isNotEmpty()
            .allSatisfy(key -> assertThat(detail).contains("FK " + key.get("baseColumns").asText()));
        assertThat(Files.readString(Examples.output("export-no-adapters").resolve("model.json")))
            .doesNotContain("\"adapters\"");
    }

    private static String simpleName(final JsonNode type) {
        final String name = type.asText();
        return name.substring(name.lastIndexOf('.') + 1);
    }

    private static void assertReportNamesSameRoles(final JsonNode document, final String report) {
        int typesWithRole = 0;
        for (final JsonNode type : document.get("types")) {
            if (type.get("roles").isEmpty()) {
                continue;
            }
            typesWithRole++;
            String ddd = "";
            String hexagonal = "";
            for (final JsonNode role : type.get("roles")) {
                if ("DDD".equals(role.get("family").asText())) {
                    ddd = role.get("role").asText();
                } else {
                    hexagonal = role.get("role").asText();
                }
            }
            assertThat(report).contains("| `" + type.get("name").asText() + "` | " + ddd + " | " + hexagonal + " |");
        }
        // Only the table of the types; the section of the use cases has rows of tables.
        final int useCases = report.indexOf("\n## Use cases");
        assertThat((useCases < 0 ? report : report.substring(0, useCases)).lines().filter(line -> line.startsWith("| `")).count()).isEqualTo(typesWithRole);
    }
}
