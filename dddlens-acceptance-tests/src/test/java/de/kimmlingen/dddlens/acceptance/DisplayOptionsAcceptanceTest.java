package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import de.kimmlingen.dddlens.domain.finding.Severity;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Display options set for all diagrams, per kind of diagram and per diagram.
 */
@DisplayName("Display options")
class DisplayOptionsAcceptanceTest {

    private static final String LEGEND = "[<LG> Legend |";

    @Test
    @DisplayName("applies the most specific setting of legend, fields, methods and layout to every diagram")
    void shouldApplyTheMostSpecificSetting() throws IOException {
        final GenerationResult result = Examples.run("order-adapters", "dddlens-display-levels.yaml",
            "display-levels", true);

        assertThat(result.successful()).as("findings: %s", result.findings()).isTrue();
        final Path output = Examples.output("display-levels");
        final String overview = read(output, "domain/overview.nomnoml");
        final String aggregate = read(output, "domain/aggregate-Order.nomnoml");
        final String adapterOut = read(output, "adapter-out/adapter-out-other.nomnoml");
        assertThat(overview).as("domain diagrams have a legend and no fields").contains(LEGEND)
            .doesNotContain("customer:String").doesNotContain("+ int totalQuantity()");
        assertThat(aggregate).as("the aggregate diagram has no legend, the aggregates on the left and its methods")
            .doesNotContain(LEGEND).contains("#direction: right").contains("+ int totalQuantity()");
        assertThat(overview).doesNotContain("#direction: right");
        assertThat(read(output, "adapter-in/adapter-in-overview.nomnoml")).doesNotContain(LEGEND);
        assertThat(adapterOut).as("adapter diagrams have fields, but no methods").doesNotContain(LEGEND)
            .contains("amount: Amount").doesNotContain("+ PaymentResponse pay(PaymentRequest)");
        assertThat(read(output, "sequences/sequence-PlaceOrder.puml")).doesNotContain("legend top left");
        assertThat(read(output, "domain/overview.puml")).contains("legend top left");
        assertThat(read(output, "domain/aggregate-Order.puml")).doesNotContain("legend top left");
        GoldenFiles.assertMatches(output, "display-levels", Set.of(".nomnoml", ".puml"));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"order-markers, order", "order-adapters, order-adapters",
        "order-application-only, order-application-only"})
    @DisplayName("renders the same diagrams as before the display options when origin and versions are off")
    void shouldRenderTheEarlierDiagramsWithOriginAndVersionsOff(final String example, final String golden)
            throws IOException {
        final Path configs = Files.createDirectories(Examples.output("display-off-configs"));
        final String original = Files.readString(Path.of("../dddlens-examples", example, "dddlens.yaml"));
        // The order variants show the layer only; all other examples have no display section yet.
        final String switchedOff = original.contains("\ndisplay:\n")
            ? original.replace("  origin: layer\n", "  origin: none\n  versions: none\n")
            : original + "\ndisplay:\n  origin: none\n  versions: none\n";
        final Path config = Files.writeString(configs.resolve(example + ".yaml"), switchedOff);

        final GenerationResult result = Examples.run(example, config.toAbsolutePath().toString(),
            "display-off-" + example, false);

        assertThat(result.findings()).noneMatch(finding -> finding.severity() == Severity.ERROR);
        GoldenFiles.assertMatches(Examples.output("display-off-" + example), Path.of(
            "src/test/resources/golden/display-off", golden), "display-off/" + golden, Set.of(".nomnoml", ".puml"));
    }

    private static String read(final Path output, final String file) throws IOException {
        return Files.readString(output.resolve(file));
    }
}
