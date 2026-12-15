package de.kimmlingen.dddlens.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.application.workspace.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import de.kimmlingen.dddlens.testsupport.GitFixture;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The places of the values of properties in a repository with several modules, each with a configuration file of
 * the same name: the classes of the application were built outside the repository, the places name the file of the
 * module with the same content, with its path in the repository, and link to it on the Git host.
 */
@DisplayName("Operations: places of property values in a repository with several modules")
class PropertyPlacesAcceptanceTest {

    private static final Path RESOURCES = Path.of("src/test/resources/deployment").toAbsolutePath().normalize();

    private static final String REPOSITORY = "https://github.com/example/shipping";

    private static final String COMMIT = "0123456789abcdef0123456789abcdef01234567";

    private static final String FILE = "shipping/src/main/resources/application.yaml";

    private static Path folder;

    private static JsonNode system;

    @BeforeAll
    static void run() throws IOException {
        folder = Examples.output("property-places");
        final Path repositories = folder.resolve("repositories");
        for (final String name : List.of("charts", "shop-deploy")) {
            GitFixture.repository(RESOURCES.resolve("repositories").resolve(name), repositories.resolve(name + ".git"));
        }
        // the repository of the application: the module shipping with the sources of the example and a module of
        // tools with a configuration file of the same name
        final Path example = Examples.classes("events-config").getParent().getParent();
        final Path sources = folder.resolve("shipping-repository");
        copy(example.resolve("src"), sources.resolve("shipping/src"));
        Files.createDirectories(sources.resolve("tools/src/main/resources"));
        Files.writeString(sources.resolve("tools/src/main/resources/application.yaml"), "tools:\n  port: 8081\n",
            StandardCharsets.UTF_8);
        // the classes, built outside the repository
        final Path classes = folder.resolve("built/classes");
        copy(Examples.classes("events-config"), classes);
        final Path workspace = folder.resolve("dddlens-workspace.yaml");
        Files.writeString(workspace, """
            version: 1
            system:
              output: target/system
            applications:
              - name: shipping
                version: 1.0.0
                analysis: de.kimmlingen.dddlens:example-events-config
                config: %sdddlens.yaml
                output: target/shipping
            deployments:
              sources:
                - repository: repositories/shop-deploy.git
                  paths: [apps/]
              repositories:
                - from: https://git.example.com/shop/
                  to: repositories/
              environments:
                pattern: "shop-(?<stage>.+)"
                from: namespace
              buildDependencies: false
            documentation:
              enabled: true
              format: markdown
              directory: docs
            """.formatted(slashed(example) + "/"), StandardCharsets.UTF_8);
        final ExampleArtifactResolution examples = new ExampleArtifactResolution(artifact -> classes);
        final ArtifactResolutionPort resolution = (analysis, classpath, settings) -> examples.resolve(analysis,
            classpath, settings).withRevision(COMMIT, false).withSources(REPOSITORY, sources);
        final WorkspaceResult result = new DddlensRunner(resolution, new ClasspathRenderers(Set.of()))
            .runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, null, null));
        assertThat(result.applications()).as(result.toString()).noneMatch(application -> application.failed());
        system = new ObjectMapper().readTree(folder.resolve("target/system/system.json").toFile());
    }

    @Test
    @DisplayName("names the file of the module with the same content by its path in the repository in the export")
    void shouldNameThePathInTheRepositoryInTheExport() {
        final List<String> places = new ArrayList<>();
        system.path("deployment").path("properties").forEach(property -> property.path("values").forEach(value -> {
            if (!value.path("place").asText().isEmpty()) {
                places.add(value.path("place").asText());
            }
        }));

        assertThat(places).isNotEmpty().allSatisfy(place -> assertThat(place).startsWith("shipping/src/main/"
            + "resources/application"));
        assertThat(places).contains(FILE + ":13").noneMatch(place -> place.startsWith("tools/"));
    }

    @Test
    @DisplayName("links the place on the page of the application to the file on the Git host as in the golden file")
    void shouldLinkThePlaceOnThePage() throws IOException {
        final String page = Files.readString(folder.resolve("docs/shipping.md"), StandardCharsets.UTF_8);
        final int start = page.indexOf("## Properties per environment");
        assertThat(start).as(page).isNotNegative();
        final int end = page.indexOf("\n## ", start + 1);
        final String section = page.substring(start, end < 0 ? page.length() : end);

        assertThat(section).contains("[`" + FILE + ":13`](" + REPOSITORY + "/blob/" + COMMIT + "/" + FILE + "#L13)")
            .doesNotContain("tools/src/main/resources").doesNotContain(slashed(folder));
        final Path golden = Path.of("src/test/resources/golden/deployment/shipping-properties-modules.md");
        if (Boolean.getBoolean("dddlens.updateGolden")) {
            Files.createDirectories(golden.getParent());
            Files.writeString(golden, section, StandardCharsets.UTF_8);
        }
        assertThat(section).isEqualToNormalizingNewlines(Files.readString(golden, StandardCharsets.UTF_8));
    }

    private static void copy(final Path from, final Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (final Path file : files.toList()) {
                final Path target = to.resolve(from.relativize(file).toString());
                if (Files.isDirectory(file)) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static String slashed(final Path path) {
        return path.toAbsolutePath().normalize().toString().replace('\\', '/');
    }
}
