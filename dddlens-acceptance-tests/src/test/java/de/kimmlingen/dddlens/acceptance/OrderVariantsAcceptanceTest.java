package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.domain.finding.Severity;
import java.io.IOException;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The order example described only with markers, only with YAML and mixed renders identical diagrams.
 */
@DisplayName("Order example in three variants")
class OrderVariantsAcceptanceTest {

    private static final Set<String> DIAGRAMS = Set.of(".nomnoml", ".puml");

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"order-markers", "order-yaml", "order-mixed"})
    @DisplayName("renders the same diagrams as the golden files")
    void shouldRenderIdenticalDiagrams(final String example) throws IOException {
        final var result = Examples.run(example, example, false);

        assertThat(result.findings()).noneMatch(finding -> finding.severity() == Severity.ERROR);
        GoldenFiles.assertMatches(Examples.output(example), "order", DIAGRAMS);
    }
}
