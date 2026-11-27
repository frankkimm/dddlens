package de.kimmlingen.dddlens.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Access of port methods to tables set in the configuration: the example {@code order-adapters} with
 * {@code dddlens-access.yaml} sets its read port to write, leaves the table {@code orders} out for the save method and
 * has two entries that take no effect.
 */
@DisplayName("Access of port methods to tables set in the configuration")
class AccessOverrideAcceptanceTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    @DisplayName("takes the set access before the derived one, leaves tables out and reports entries without effect")
    void shouldTakeTheSetAccess() throws IOException {
        Examples.run("order-adapters", "dddlens-access.yaml", "access-override", false);
        final Path output = Examples.output("access-override");
        final JsonNode model = JSON.readTree(output.resolve("model.json").toFile());

        final JsonNode find = useCase(model, "FindOrderUseCase");
        assertThat(tables(find)).isNotEmpty().allSatisfy(table -> {
            assertThat(table.path("access").asText()).isEqualTo("WRITE");
            assertThat(table.path("accessSource").asText()).isEqualTo("configuration");
        });
        final JsonNode place = useCase(model, "PlaceOrderUseCase");
        assertThat(tables(place)).extracting(table -> table.path("name").asText())
            .containsExactly("order_line", "order_tags");
        assertThat(tables(place)).allSatisfy(table -> assertThat(table.has("accessSource")).isFalse());
        assertThat(model.path("findings").findValuesAsText("code")).contains("DDDLENS-131", "DDDLENS-132");

        final String report = Files.readString(output.resolve("report.md"), StandardCharsets.UTF_8);
        assertThat(report).contains("table `orders` (W, set)");
        assertThat(Files.readString(output.resolve("use-cases/use-case-FindOrderUseCase.nomnoml"),
            StandardCharsets.UTF_8)).contains("orders (W, set)");
    }

    @Test
    @DisplayName("leaves the outputs as they are without settings")
    void shouldLeaveTheOutputsWithoutSettings() throws IOException {
        Examples.run("order-adapters", "access-none", false);
        final JsonNode model = JSON.readTree(Examples.output("access-none").resolve("model.json").toFile());

        assertThat(model.toString()).doesNotContain("accessSource");
        assertThat(model.path("findings").findValuesAsText("code")).doesNotContain("DDDLENS-131", "DDDLENS-132");
    }

    private static JsonNode useCase(final JsonNode model, final String name) {
        for (final JsonNode useCase : model.path("useCases")) {
            if (useCase.path("entry").asText().endsWith("." + name)) {
                return useCase;
            }
        }
        throw new AssertionError("no use case " + name);
    }

    private static List<JsonNode> tables(final JsonNode useCase) {
        final List<JsonNode> tables = new ArrayList<>();
        useCase.path("endpoints").forEach(endpoint -> {
            if ("TABLE".equals(endpoint.path("kind").asText())) {
                tables.add(endpoint);
            }
        });
        return tables;
    }
}
