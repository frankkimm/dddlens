package de.kimmlingen.dddlens.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The views of the use cases of the examples against the expectations determined by hand from their code
 * ({@code use-cases/expected.yaml}): participants per layer, access to the aggregates, endpoints, open ends, and
 * nothing outside the chain. Two runs give the same views.
 */
@DisplayName("Views of the use cases")
class UseCaseViewsAcceptanceTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static final JsonNode EXPECTED = expected();

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"order-adapters", "order-spring", "library-contexts"})
    @DisplayName("show every use case of an example as expected, the same in two runs")
    void shouldShowTheUseCasesAsExpected(final String example) throws IOException {
        Examples.run(example, "use-cases-" + example, false);
        final Path output = Examples.output("use-cases-" + example);
        final String export = Files.readString(output.resolve("model.json"), StandardCharsets.UTF_8);
        final JsonNode useCases = JSON.readTree(export).path("useCases");

        final JsonNode expected = EXPECTED.path(example);
        assertThat(expected.isObject()).as("expectations of " + example).isTrue();
        final String report = Files.readString(output.resolve("report.md"), StandardCharsets.UTF_8);
        for (final var entry : expected.properties()) {
            assertUseCase(example + "/" + entry.getKey(), find(useCases, entry.getKey()), entry.getValue());
            // Report and export come from the same views: every use case has its row, every table names it.
            assertThat(report).as("row of " + entry.getKey()).containsPattern("\\| \\**" + entry.getKey()
                + "\\** \\| " + entry.getValue().path("kind").asText() + " \\|");
            for (final JsonNode table : entry.getValue().path("endpoints").path("TABLE")) {
                assertThat(report).as("table " + table.asText()).containsPattern("\\| `" + table.asText()
                    + "` \\| [^\\n]*" + entry.getKey());
            }
        }
        assertThat(output.resolve("use-cases")).isDirectoryContaining(path -> path.getFileName().toString()
            .endsWith(".nomnoml"));

        Examples.run(example, "use-cases-" + example + "-again", false);
        assertThat(Files.readString(Examples.output("use-cases-" + example + "-again").resolve("model.json"),
            StandardCharsets.UTF_8)).isEqualTo(export);
        GoldenFiles.assertSameContent(output.resolve("use-cases"),
            Examples.output("use-cases-" + example + "-again").resolve("use-cases"), Set.of(".nomnoml", ".puml"));
    }

    private static void assertUseCase(final String name, final JsonNode actual, final JsonNode expected) {
        assertThat(actual.isMissingNode()).as(name + " has a view").isFalse();
        assertThat(actual.path("kind").asText()).as(name + ": kind").isEqualTo(expected.path("kind").asText());
        if (expected.has("input")) {
            assertThat(simple(actual.path("input").asText())).as(name + ": input")
                .isEqualTo(expected.path("input").asText());
        }
        if (expected.has("entryKind")) {
            assertThat(actual.path("entryKind").asText()).as(name + ": entry").isEqualTo(
                expected.path("entryKind").asText());
        }
        if (expected.has("channel")) {
            assertThat(actual.path("channel").asText()).as(name + ": channel").isEqualTo(
                expected.path("channel").asText());
        }
        final Map<String, Set<String>> layers = new TreeMap<>();
        final List<String> callers = new ArrayList<>();
        for (final JsonNode participant : actual.path("participants")) {
            layers.computeIfAbsent(participant.path("layer").asText(), key -> new TreeSet<>())
                .add(simple(participant.path("type").asText()));
            if ("CALLER".equals(participant.path("reach").asText())) {
                callers.add(simple(participant.path("type").asText()));
            }
        }
        assertThat(layers).as(name + ": participants per layer").isEqualTo(byKey(expected.path("participants")));
        if (expected.has("callers")) {
            assertThat(callers).as(name + ": callers").containsExactlyElementsOf(names(expected.path("callers")));
        }
        final Map<String, String> aggregates = new TreeMap<>();
        actual.path("aggregates").forEach(aggregate -> aggregates.put(simple(aggregate.path("aggregate").asText()),
            aggregate.path("access").asText()));
        final Map<String, String> expectedAggregates = new TreeMap<>();
        expected.path("aggregates").properties().forEach(entry -> expectedAggregates.put(entry.getKey(),
            entry.getValue().asText()));
        assertThat(aggregates).as(name + ": aggregates").isEqualTo(expectedAggregates);
        final Map<String, Set<String>> endpoints = new TreeMap<>();
        actual.path("endpoints").forEach(endpoint -> endpoints.computeIfAbsent(endpoint.path("kind").asText(),
            key -> new TreeSet<>()).add(endpoint.path("name").asText()));
        assertThat(endpoints).as(name + ": endpoints").isEqualTo(byKey(expected.path("endpoints")));
        final List<String> openEnds = new ArrayList<>();
        actual.path("openEnds").forEach(open -> openEnds.add(open.path("reason").asText()));
        assertThat(openEnds).as(name + ": open ends").containsExactlyInAnyOrderElementsOf(
            names(expected.path("openEnds")));
        final Set<String> all = new TreeSet<>();
        layers.values().forEach(all::addAll);
        assertThat(all).as(name + ": nothing outside the chain").doesNotContainAnyElementsOf(
            names(expected.path("absent")));
    }

    private static JsonNode find(final JsonNode useCases, final String name) {
        for (final JsonNode useCase : useCases) {
            if (simple(useCase.path("entry").asText()).equals(name)) {
                return useCase;
            }
        }
        return JSON.missingNode();
    }

    private static Map<String, Set<String>> byKey(final JsonNode node) {
        final Map<String, Set<String>> result = new TreeMap<>();
        node.properties().forEach(entry -> result.put(entry.getKey(), new TreeSet<>(names(entry.getValue()))));
        return result;
    }

    private static List<String> names(final JsonNode node) {
        final List<String> names = new ArrayList<>();
        node.forEach(element -> names.add(element.asText()));
        return names;
    }

    private static String simple(final String qualified) {
        return qualified.substring(qualified.lastIndexOf('.') + 1);
    }

    private static JsonNode expected() {
        try (var stream = UseCaseViewsAcceptanceTest.class.getResourceAsStream("/use-cases/expected.yaml")) {
            return new ObjectMapper(new YAMLFactory()).readTree(stream);
        } catch (final IOException e) {
            throw new IllegalStateException("Cannot read the expectations of the use case views", e);
        }
    }
}
