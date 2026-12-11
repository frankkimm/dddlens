package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.analysis.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalysisResult;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeApplicationCommand;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proposes bounded contexts for an application cut by its subject first, and none for applications cut by layers.
 * The proposal only goes into the analysis; a normal run without declared parts keeps one bounded context.
 */
@DisplayName("Bounded contexts proposed by the analysis")
class PartitionProposalAcceptanceTest {

    @Test
    @DisplayName("proposes lending and catalogue with their reason and writes them into the configuration")
    void shouldProposeBoundedContexts() throws IOException {
        final Path output = Examples.output("analysis-partitions/library-contexts");
        final Path config = output.resolve("dddlens.yaml");
        Files.deleteIfExists(config);

        final AnalysisResult result = analyze("library-contexts", config, output.resolve("analysis"));

        assertThat(Files.readString(config, StandardCharsets.UTF_8)).contains("partitionKind: bounded-context",
            "  - name: catalogue\n    packages: [catalogue..]", "  - name: lending\n    packages: [lending..]");
        assertThat(Files.readString(result.report(), StandardCharsets.UTF_8)).contains("## Partitioning",
            "| lending | `lending..` | own layer packages: application, domain |");
        assertThat(Files.readString(result.export(), StandardCharsets.UTF_8)).contains("\"partitions\"");
        GoldenFiles.assertMatches(output, "analysis-partitions/library-contexts", java.util.Set.of("dddlens.yaml",
            "analysis-report.md", "analysis.json"));
    }

    @Test
    @DisplayName("keeps one bounded context in a normal run of the configuration without parts")
    void shouldKeepOneContextWithoutDeclaration() {
        assertThat(Examples.buildModel("library-contexts").model().partitioning().declared()).isFalse();
    }

    @Test
    @DisplayName("proposes nothing for an application cut by layers first and says why")
    void shouldProposeNothingForLayers() throws IOException {
        final Path output = Examples.output("analysis-partitions/order-adapters");
        final Path config = output.resolve("dddlens.yaml");
        Files.deleteIfExists(config);

        final AnalysisResult result = analyze("order-adapters", config, output.resolve("analysis"));

        assertThat(Files.readString(config, StandardCharsets.UTF_8)).doesNotContain("partitions:");
        assertThat(Files.readString(result.report(), StandardCharsets.UTF_8))
            .contains("No bounded contexts proposed: cut by layers first");
    }

    private static AnalysisResult analyze(final String example, final Path config, final Path analysis) {
        return new DddlensRunner().analyzeApplication().execute(new AnalyzeApplicationCommand(new AnalysisInput(
            List.of(Examples.classes(example)), Examples.classpath()).withApplication(example, "1.0.0"), config,
            analysis, AnalysisOptions.DEFAULT));
    }
}
