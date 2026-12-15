package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.adapter.out.maven.MimaArtifactResolutionAdapter;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import de.kimmlingen.dddlens.bootstrap.DddlensRequest;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * One real image of every kind of diagram of an application, rendered from PlantUML and compared with golden files:
 * overview, aggregate, inbound and outbound adapters and sequences of an application with domain layer, the domain
 * picture and its areas of an application without. The images of the system overview are compared in
 * {@link SystemOverviewAcceptanceTest}; the other tests check texts and use no renderer.
 */
@Tag("slow")
@DisplayName("Images of every kind of diagram")
class ImageKindsAcceptanceTest {

    /** Images without the version in the footer: its length changes the layout, so they stay the same per release. */
    private static final String IMAGES = """

        display:
          versions: none
        output:
          formats: [plantuml, svg]
          svg:
            sources: [plantuml]
            isolation: in-process
        """;

    @Test
    @DisplayName("renders domain, adapter and sequence diagrams of an application with domain layer")
    void shouldRenderTheDiagramsOfAnApplicationWithDomainLayer() throws IOException {
        final Path output = run("order-adapters", "image-kinds-domain");

        assertThat(kinds(output)).contains("domain/overview.plantuml.svg", "domain/aggregate-Order.plantuml.svg")
            .anyMatch(path -> path.startsWith("adapter-in/")).anyMatch(path -> path.startsWith("adapter-out/"))
            .anyMatch(path -> path.startsWith("sequences/"));
        assertImages(output, "image-kinds/domain");
    }

    @Test
    @DisplayName("renders the domain picture and its areas of an application without domain layer")
    void shouldRenderThePictureOfAnApplicationWithoutDomainLayer() throws IOException {
        final Path output = run("order-application-only", "image-kinds-model");

        assertThat(kinds(output)).anyMatch(path -> path.contains("/area-"));
        assertImages(output, "image-kinds/model");
    }

    private static Path run(final String example, final String name) throws IOException {
        final Path base = Examples.classes(example).getParent().getParent();
        final Path config = Examples.output(name).getParent().resolve(name + ".yaml");
        Files.createDirectories(config.getParent());
        // the section output of the example gives way to the one with images; a key may be given only once
        Files.writeString(config, Files.readString(base.resolve("dddlens.yaml"), StandardCharsets.UTF_8)
            .replaceAll("(?m)^output:\\R(?:[ \\t].*\\R?)*", "") + IMAGES, StandardCharsets.UTF_8);
        final GenerationResult result = new DddlensRunner(new MimaArtifactResolutionAdapter(),
            new ClasspathRenderers(Set.of())).run(new DddlensRequest(config, List.of(Examples.classes(example)),
                Examples.classpath(), Examples.output(name), false));
        assertThat(result.findings()).extracting(finding -> finding.category().code())
            .doesNotContain("DDDLENS-114");
        return Examples.output(name);
    }

    /**
     * Checks that no frames or boxes of an image overlap and compares all images with the golden files.
     *
     * @param output output of the run
     * @param golden name of the golden folder
     * @throws IOException if a file cannot be read or copied
     */
    private static void assertImages(final Path output, final String golden) throws IOException {
        final Path images = Examples.output(golden.replace('/', '-') + "-golden");
        for (final String image : kinds(output)) {
            assertThat(SvgBoxes.overlaps(Files.readString(output.resolve(image), StandardCharsets.UTF_8), true))
                .as("overlapping boxes in %s", image).isEmpty();
            final Path target = images.resolve(image);
            Files.createDirectories(target.getParent());
            Files.copy(output.resolve(image), target, StandardCopyOption.REPLACE_EXISTING);
        }
        GoldenFiles.assertMatches(images, golden, Set.of(".svg"));
    }

    private static List<String> kinds(final Path output) throws IOException {
        try (Stream<Path> files = Files.walk(output)) {
            return files.filter(file -> file.getFileName().toString().endsWith(".plantuml.svg"))
                .map(file -> output.relativize(file).toString().replace('\\', '/')).sorted().toList();
        }
    }
}
