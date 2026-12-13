package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.adapter.out.maven.MimaArtifactResolutionAdapter;
import de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExportReaderAdapter;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import de.kimmlingen.dddlens.bootstrap.DddlensRequest;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.export.ExportedViews;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Images of the diagrams rendered by dddlens itself, from the PlantUML and from the nomnoml text.
 */
@Tag("slow")
@DisplayName("Images of the diagrams")
class RenderFormatsAcceptanceTest {

    /**
     * Images without the version in the footer: its length changes the layout, so they stay the same per release.
     * {@code output} comes last, so that tests can append further output settings.
     */
    private static final String IMAGES = """

        display:
          versions: none
        output:
          formats: [nomnoml, plantuml, html, svg]
          svg:
            sources: [plantuml, nomnoml]
            isolation: in-process
        """;

    @Test
    @DisplayName("renders well-formed SVGs of both text forms for every diagram, sequences in PlantUML only")
    void shouldRenderImagesOfBothForms() throws Exception {
        final ClasspathRenderers renderers = new ClasspathRenderers(Set.of());
        final Path output = run(renderers, IMAGES, "images-both");

        final List<Path> texts = files(output, ".puml");
        assertThat(texts).isNotEmpty();
        for (final Path text : texts) {
            final String name = text.getFileName().toString().replace(".puml", "");
            assertThat(text.resolveSibling(name + ".plantuml.svg")).exists();
            final boolean sequence = text.getParent().getFileName().toString().equals("sequences");
            assertThat(Files.exists(text.resolveSibling(name + ".svg"))).as(name).isEqualTo(!sequence);
        }
        for (final Path image : files(output, ".svg")) {
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(image.toFile());
        }
        assertThat(renderers.provided()).extracting(coordinates -> coordinates.name())
            .containsExactly("plantuml", "nomnoml");
        final Path golden = Examples.output("images-golden");
        Files.createDirectories(golden.resolve("domain"));
        for (final String image : List.of("aggregate-Order.plantuml.svg", "aggregate-Order.svg",
            "overview.plantuml.svg", "overview.svg")) {
            Files.copy(output.resolve("domain").resolve(image), golden.resolve("domain").resolve(image),
                StandardCopyOption.REPLACE_EXISTING);
        }
        Files.copy(output.resolve("diagrams.md"), golden.resolve("diagrams.md"), StandardCopyOption.REPLACE_EXISTING);
        GoldenFiles.assertMatches(golden, "images", Set.of(".svg", ".md"));
        assertThat(Files.readString(output.resolve("index.html"), StandardCharsets.UTF_8)).contains(
            "<a href=\"report.html\">Assignment report</a>", "value=\"default\" checked> PlantUML",
            "<img src=\"domain/overview.plantuml.svg\" alt=\"Overview\" data-default=\"domain/overview.plantuml.svg\""
                + " data-alternative=\"domain/overview.svg\">",
            "<a href=\"domain/overview.html\">interactive (nomnoml)</a>");
        assertThat(output.resolve("report.html")).content(StandardCharsets.UTF_8).contains("<table>");

        // the model export names every diagram with the images written of it, so that the web UI derives no names
        final List<ExportedViews.Diagram> diagrams = new ModelExportReaderAdapter().read(Files.readString(
            output.resolve("model.json"), StandardCharsets.UTF_8), "images").views().diagrams();
        assertThat(diagrams).isNotEmpty().allSatisfy(diagram -> {
            if (diagram.nomnoml() != null) {
                assertThat(output.resolve(diagram.nomnoml())).exists();
            }
            assertThat(output.resolve(diagram.plantUml())).exists();
        });
        assertThat(diagrams).filteredOn(diagram -> diagram.kind().equals("DOMAIN_AGGREGATE")).first()
            .satisfies(aggregate -> {
                assertThat(aggregate.subject()).endsWith(".Order");
                assertThat(aggregate.nomnoml()).isEqualTo("domain/aggregate-Order.svg");
                assertThat(aggregate.plantUml()).isEqualTo("domain/aggregate-Order.plantuml.svg");
            });
        assertThat(diagrams).filteredOn(diagram -> diagram.kind().equals("SEQUENCE"))
            .allSatisfy(sequence -> {
                assertThat(sequence.nomnoml()).isNull();
                assertThat(sequence.subject()).isNotNull();
            });
    }

    @Test
    @DisplayName("shows the nomnoml images on a page with its own name, sequences still from PlantUML")
    void shouldShowTheChosenForm() throws IOException {
        final Path output = run(new ClasspathRenderers(Set.of()), IMAGES.replace("output:\n", "output:\n"
            + "  language: de\n").replace("    isolation: in-process\n", "    isolation: in-process\n"
                + "  page:\n    source: nomnoml\n    name: bilder.md\n"), "images-nomnoml");

        assertThat(output.resolve("diagrams.md")).doesNotExist();
        final Path golden = Examples.output("images-nomnoml-golden");
        Files.createDirectories(golden);
        Files.copy(output.resolve("bilder.md"), golden.resolve("bilder.md"), StandardCopyOption.REPLACE_EXISTING);
        GoldenFiles.assertMatches(golden, "images-nomnoml", Set.of(".md"));
    }

    @Test
    @DisplayName("removes the page of an earlier run when the page is switched off")
    void shouldRemoveThePageWhenSwitchedOff() throws IOException {
        final Path output = run(new ClasspathRenderers(Set.of()), IMAGES, "images-off");
        assertThat(output.resolve("diagrams.md")).exists();

        run(new ClasspathRenderers(Set.of()), IMAGES + "  page:\n    enabled: false\n", "images-off");

        assertThat(output.resolve("diagrams.md")).doesNotExist();
        assertThat(Files.readString(output.resolve("index.html"), StandardCharsets.UTF_8))
            .doesNotContain("diagrams.md");
    }

    @Test
    @DisplayName("reports a renderer that cannot be resolved and writes all other outputs")
    void shouldReportAnUnavailableRenderer() throws IOException {
        final ClasspathRenderers renderers = new ClasspathRenderers(Set.of("plantuml"));
        final Path output = run(renderers, IMAGES, "images-unavailable");

        assertThat(files(output, ".plantuml.svg")).isEmpty();
        assertThat(files(output, ".svg")).isNotEmpty();
        assertThat(files(output, ".puml")).isNotEmpty();
        assertThat(Files.readString(output.resolve("report.md"), StandardCharsets.UTF_8)).contains("DDDLENS-114",
            "The renderer plantuml is not available");
    }

    @Test
    @DisplayName("resolves no renderer and writes no image without the format svg")
    void shouldResolveNothingWithoutSvg() throws IOException {
        final ClasspathRenderers renderers = new ClasspathRenderers(Set.of());
        final Path output = run(renderers, "\n\noutput:\n  formats: [nomnoml, plantuml, html]\n", "images-none");

        assertThat(renderers.provided()).isEmpty();
        assertThat(files(output, ".svg")).isEmpty();
    }

    private static Path run(final ClasspathRenderers renderers, final String output, final String name)
            throws IOException {
        final Path example = Examples.classes("order-adapters").getParent().getParent();
        final Path config = Examples.output(name).getParent().resolve(name + ".yaml");
        Files.createDirectories(config.getParent());
        Files.writeString(config, Files.readString(example.resolve("dddlens.yaml"), StandardCharsets.UTF_8) + output,
            StandardCharsets.UTF_8);
        final GenerationResult result = new DddlensRunner(new MimaArtifactResolutionAdapter(), renderers)
            .run(new DddlensRequest(config, List.of(Examples.classes("order-adapters")), Examples.classpath(),
                Examples.output(name), false));
        assertThat(result.findings()).extracting(Finding::category)
            .allMatch(category -> category == FindingCategory.IMAGE_NOT_RENDERED || category.code().compareTo(
                "DDDLENS-114") != 0);
        return Examples.output(name);
    }

    private static List<Path> files(final Path directory, final String suffix) throws IOException {
        try (Stream<Path> files = Files.walk(directory)) {
            return files.filter(file -> file.getFileName().toString().endsWith(suffix)).sorted().toList();
        }
    }
}
