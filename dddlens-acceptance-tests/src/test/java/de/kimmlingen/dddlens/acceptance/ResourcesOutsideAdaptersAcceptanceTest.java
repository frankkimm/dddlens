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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A service whose REST class lies in a package {@code resources}, outside the adapter packages, and takes path and
 * operations from an interface as the build generates it, without a section {@code adapters} in its configuration;
 * a second application calls it through a REST client.
 */
@DisplayName("REST classes outside the adapter packages")
class ResourcesOutsideAdaptersAcceptanceTest {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"))
        .toAbsolutePath().normalize();

    @Test
    @DisplayName("offers the interface of the REST class, matches the client of the other application and notes it")
    void shouldOfferTheInterfaceOfAClassOutsideTheAdapterPackages() throws IOException {
        final Path folder = run("resources-outside-adapters", EXAMPLES.resolve("lending-resources/dddlens.yaml"));

        final JsonNode system = new ObjectMapper().readTree(folder.resolve("target/system/system.json").toFile());
        assertThat(participant(system, "lending").path("offered").toString()).contains(
            "\"adapter\":\"com.example.lending.resources.LoansResource\"",
            "\"method\":\"POST\",\"path\":\"/loans\"");
        assertThat(system.path("interfaceRelations").toString()).contains(
            "{\"participant\":\"kiosk\",\"client\":\"com.example.kiosk.adapter.out.loans.LoansClient\"}",
            "{\"participant\":\"lending\",\"interface\":\"com.example.lending.resources.LoansResource\"}");
        final String model = Files.readString(folder.resolve("target/lending/model.json"), StandardCharsets.UTF_8);
        assertThat(model).contains("DDDLENS-153", "com.example.lending.resources.LoansResource offers an interface"
            + " but lies outside the package of inbound adapters; set adapters.in.package to classify it explicitly.");
        final JsonNode resource = type(new ObjectMapper().readTree(model), "com.example.lending.resources.LoansResource");
        assertThat(resource.path("roles").toString()).contains("PRIMARY_ADAPTER");
    }

    @Test
    @DisplayName("offers the interface also without a profile set")
    void shouldOfferTheInterfaceWithoutAProfile() throws IOException {
        final Path folder = Examples.output("resources-outside-adapters-auto");
        final Path config = config(folder, "profile: hexagonal-application\n", "");

        run("resources-outside-adapters-auto", config);

        final JsonNode system = new ObjectMapper().readTree(folder.resolve("target/system/system.json").toFile());
        assertThat(participant(system, "lending").path("offered").toString()).contains(
            "\"adapter\":\"com.example.lending.resources.LoansResource\"");
        assertThat(system.path("interfaceRelations").toString()).contains(
            "{\"participant\":\"lending\",\"interface\":\"com.example.lending.resources.LoansResource\"}");
    }

    @Test
    @DisplayName("notes nothing when the configured package of inbound adapters covers the REST class")
    void shouldNotNoteAClassTheConfiguredPackageCovers() throws IOException {
        final Path folder = Examples.output("resources-outside-adapters-configured");
        final Path config = config(folder, "scope:", """
            adapters:
              in:
                package: resources..

            scope:""");

        run("resources-outside-adapters-configured", config);

        final JsonNode system = new ObjectMapper().readTree(folder.resolve("target/system/system.json").toFile());
        assertThat(participant(system, "lending").path("offered").toString()).contains(
            "\"adapter\":\"com.example.lending.resources.LoansResource\"");
        assertThat(Files.readString(folder.resolve("target/lending/model.json"), StandardCharsets.UTF_8))
            .doesNotContain("DDDLENS-153");
    }

    /**
     * Writes a copy of the configuration of the service with one part replaced.
     */
    private static Path config(final Path folder, final String part, final String replacement) throws IOException {
        Files.createDirectories(folder);
        final String original = Files.readString(EXAMPLES.resolve("lending-resources/dddlens.yaml"),
            StandardCharsets.UTF_8).replace("\r\n", "\n");
        assertThat(original).contains(part);
        return Files.writeString(folder.resolve("lending.yaml"), original.replace(part, replacement),
            StandardCharsets.UTF_8);
    }

    /**
     * Runs the service with the given configuration and the kiosk calling it, and returns the folder of the outputs.
     */
    private static Path run(final String name, final Path config) throws IOException {
        final Path folder = Examples.output(name);
        Files.createDirectories(folder);
        final Path workspace = Files.writeString(folder.resolve("dddlens-workspace.yaml"), """
            version: 1
            system:
              output: target/system
            applications:
              - name: lending
                version: 1.0.0
                analysis: com.example.examples:lending-resources:1.0
                config: %1$s
                output: target/lending
              - name: kiosk
                version: 1.0.0
                analysis: com.example.examples:lending-kiosk:1.0
                config: %2$s/lending-kiosk/dddlens.yaml
                output: target/kiosk
            """.formatted(config.toString().replace('\\', '/'), EXAMPLES.toString().replace('\\', '/')),
            StandardCharsets.UTF_8);

        final WorkspaceResult result = new DddlensRunner(ExampleArtifactResolution.examples()).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, null, null));

        assertThat(result.applications()).as(result.toString()).noneMatch(application -> application.failed());
        return folder;
    }

    private static JsonNode participant(final JsonNode system, final String name) {
        for (final JsonNode participant : system.path("participants")) {
            if (name.equals(participant.path("name").asText())) {
                return participant;
            }
        }
        throw new AssertionError("no participant " + name);
    }

    private static JsonNode type(final JsonNode model, final String name) {
        for (final JsonNode type : model.path("types")) {
            if (name.equals(type.path("name").asText())) {
                return type;
            }
        }
        throw new AssertionError("no type " + name);
    }
}
