package de.kimmlingen.dddlens.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Kind of the use cases from what they reach")
class UseCaseKindsAcceptanceTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    @DisplayName("takes a use case with plain parameters that only reads as reading everywhere; only the writing one "
        + "gets a sequence diagram")
    void shouldTakeAUseCaseThatOnlyReadsAsReading() throws IOException {
        // the example draws no sequences; a copy of its configuration switches them on
        final Path configs = Files.createDirectories(Examples.output("use-case-kinds-config"));
        final String text = Files.readString(Path.of("../dddlens-examples/order-modules/dddlens.yaml"),
            StandardCharsets.UTF_8) + "\ndiagrams:\n  sequences: true\n";
        final Path config = Files.writeString(configs.resolve("order-modules.yaml"), text, StandardCharsets.UTF_8);
        final GenerationResult result = Examples.runModulesNamed("order-modules", config.toAbsolutePath().toString(),
            "use-case-kinds", "order-modules");
        final Path output = Examples.output("use-case-kinds");
        final JsonNode model = JSON.readTree(output.resolve("model.json").toFile());

        assertThat(result.successful()).isTrue();
        assertThat(kind(model, "CheckOrder")).isEqualTo("READ");
        assertThat(kind(model, "PlaceOrder")).isEqualTo("WRITE");
        assertThat(sequences(output)).anyMatch(name -> name.contains("PlaceOrder"))
            .noneMatch(name -> name.contains("CheckOrder"));
        assertThat(Files.readString(output.resolve("report.md"), StandardCharsets.UTF_8)).contains("CheckOrder");
    }

    @Test
    @DisplayName("keeps a use case taking a query reading and reports a writing access it reaches")
    void shouldReportAQueryThatWrites() throws IOException {
        Examples.run("order-adapters", "dddlens-access.yaml", "use-case-kinds-conflict", false);
        final JsonNode model = JSON.readTree(Examples.output("use-case-kinds-conflict").resolve("model.json")
            .toFile());

        assertThat(kind(model, "FindOrderUseCase")).isEqualTo("READ");
        assertThat(model.path("findings").findValuesAsText("code")).contains("DDDLENS-133");
    }

    private static String kind(final JsonNode model, final String name) {
        for (final JsonNode useCase : model.path("useCases")) {
            if (useCase.path("entry").asText().endsWith("." + name)) {
                return useCase.path("kind").asText();
            }
        }
        throw new AssertionError("no use case " + name);
    }

    private static Stream<String> sequences(final Path output) throws IOException {
        try (Stream<Path> files = Files.walk(output)) {
            return files.map(file -> file.getFileName().toString())
                .filter(name -> name.startsWith("sequence") && !name.endsWith(".svg") && !name.endsWith(".png"))
                .toList().stream();
        }
    }
}
