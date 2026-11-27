package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.model.ImageRequest;
import de.kimmlingen.dddlens.application.port.in.GenerationResult;
import de.kimmlingen.dddlens.application.port.out.ImageRenderPort;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.ServiceLoader;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The overview image of the self description, the largest image dddlens draws of itself, rendered for real from
 * PlantUML: no box lies across a frame. Graphviz needs {@code newrank} for that; without it the same text gives
 * overlapping frames, which the second test shows when counter-checks are switched on (it takes half a minute).
 */
@Tag("slow")
@DisplayName("Overview image of the own architecture")
class SelfOverviewImageAcceptanceTest {

    private static final Duration TIMEOUT = Duration.ofMinutes(5);

    @Test
    @DisplayName("renders the overview without boxes lying across frames")
    void shouldRenderTheOverviewWithoutOverlaps() throws IOException {
        final Path overview = renderOverview("self-overview");

        assertThat(SvgBoxes.overlaps(Files.readString(overview, StandardCharsets.UTF_8), true)).isEmpty();
    }

    @Test
    @DisplayName("finds overlapping frames in the same overview laid out without newrank")
    @EnabledIfSystemProperty(named = "dddlens.counterChecks", matches = "true",
        disabledReason = "counter-check of the overlap test; run with -Ddddlens.counterChecks=true")
    void shouldFindOverlapsWithoutNewrank() throws IOException {
        final Path text = Examples.output("self-overview").resolve("domain/overview.puml");
        if (!Files.exists(text)) {
            renderOverview("self-overview");
        }
        final String withoutNewrank = Files.readString(text, StandardCharsets.UTF_8).replace(" newrank=true;", "");
        assertThat(withoutNewrank).doesNotContain("newrank");

        final String svg = plantUml().render(List.of(new ImageRequest("overview", withoutNewrank)), settings())
            .getFirst().svg();

        assertThat(SvgBoxes.overlaps(svg, true)).isNotEmpty();
    }

    /**
     * Runs the self description with the overview as only diagram and only PlantUML images.
     *
     * @param name name of the output folder
     * @return the overview image
     * @throws IOException if a file cannot be written
     */
    private static Path renderOverview(final String name) throws IOException {
        String configuration = SelfDescription.configuration();
        configuration = SelfDescription.replaceLine(configuration, "  adapters: true", "  adapters: false");
        configuration = SelfDescription.replaceLine(configuration,
            "  sequences: true                 # one sequence per use case processing a command",
            "  sequences: false\n  perArea: false");
        configuration = SelfDescription.replaceLine(configuration,
            "  formats: [nomnoml, plantuml, html, svg]   # svg: images rendered by dddlens itself, shown on "
                + "gallery/self/diagrams.md", "  formats: [plantuml, svg]");
        configuration = SelfDescription.replaceLine(configuration, "    sources: [plantuml, nomnoml]",
            "    sources: [plantuml]\n    isolation: in-process");

        final GenerationResult result = SelfDescription.run(configuration, new ClasspathRenderers(Set.of()), name);

        SelfDescription.assertOnlyKnownMutualUses(result.findings());
        final Path overview = Examples.output(name).resolve("domain/overview.plantuml.svg");
        assertThat(overview).exists();
        return overview;
    }

    private static ImageRenderPort plantUml() {
        return ServiceLoader.load(ImageRenderPort.class).stream().map(ServiceLoader.Provider::get)
            .filter(renderer -> renderer.name().equals("plantuml")).findFirst().orElseThrow();
    }

    private static ImageSettings settings() {
        final ImageSettings defaults = ImageSettings.defaults();
        return new ImageSettings(defaults.sources(), defaults.layout(), defaults.background(), defaults.versions(),
            TIMEOUT, defaults.isolation());
    }
}
