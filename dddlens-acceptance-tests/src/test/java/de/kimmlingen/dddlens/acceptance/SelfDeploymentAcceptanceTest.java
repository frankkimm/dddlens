package de.kimmlingen.dddlens.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.adapter.out.maven.MimaArtifactResolutionAdapter;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The chart of dddlens in the self description: the section {@code deployments} of
 * {@code src/dddlens/dddlens-workspace.yaml}, taken as it is, delivers the web UI to its environments, and the
 * operations view finds nothing to complain about. The application is analysed with one small module only, as the
 * deliveries need no more than its name.
 */
@DisplayName("The chart of dddlens in the self description")
class SelfDeploymentAcceptanceTest {

    private static final Path ROOT = SelfDescription.ROOT;
    private static final Path WORK = Path.of("target/acceptance/self-deployment").toAbsolutePath();

    private static JsonNode system;
    private static Path output;

    @BeforeAll
    static void run() throws IOException {
        Files.createDirectories(WORK);
        // trees of an earlier run would stay next to the new ones
        if (Files.isDirectory(WORK.resolve("system"))) {
            try (Stream<Path> old = Files.walk(WORK.resolve("system"))) {
                for (final Path file : old.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(file);
                }
            }
        }
        final String own = Files.readString(SelfDescription.WORKSPACE, StandardCharsets.UTF_8);
        final Matcher section = Pattern.compile("(?ms)^deployments:\\n.*?(?=^\\S)").matcher(own);
        assertThat(section.find()).as("the self description names its chart").isTrue();
        final String deployments = section.group().replace("repository: ../..", "repository: " + slashes(ROOT));
        final Path workspace = WORK.resolve("dddlens-workspace.yaml");
        Files.writeString(workspace, """
            version: 1
            system:
              output: system
            applications:
              - name: dddlens
                source: classes
                output: out
                directory: %s
                config: %s
                analysis:
                  - de.kimmlingen.dddlens:dddlens-spi
                deployment:
                  images: [dddlens-ui]
            """.formatted(slashes(ROOT), slashes(ROOT.resolve("src/dddlens/dddlens.yaml"))) + deployments,
            StandardCharsets.UTF_8);
        final WorkspaceResult result = new DddlensRunner(new MimaArtifactResolutionAdapter(),
            new PlaceholderRenderers()).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, RunOptions.DEFAULT, null));
        output = result.system().output();
        system = new ObjectMapper().readTree(output.resolve("system.json").toFile());
    }

    @Test
    @DisplayName("delivers the web UI to both environments with its resources")
    void shouldDeliverTheWebUi() {
        final List<String> deliveries = new ArrayList<>();
        system.path("deployment").path("deliveries").forEach(delivery -> {
            final List<String> kinds = new ArrayList<>();
            delivery.path("resources").forEach(resource -> kinds.add(resource.path("kind").asText()));
            deliveries.add(delivery.path("environment").asText() + " " + delivery.path("rendering").asText() + " "
                + delivery.path("applications") + " " + kinds.stream().sorted().toList());
        });

        assertThat(deliveries).containsExactlyInAnyOrder(
            "default RENDERED [\"dddlens\"] [ConfigMap, Deployment, PersistentVolumeClaim, Service]",
            "docker-desktop RENDERED [\"dddlens\"] [ConfigMap, Deployment, PersistentVolumeClaim, Service]");
        assertThat(output.resolve("deployment-docker-desktop-dddlens.puml")).isRegularFile();
        assertThat(output.resolve("deployment-default-dddlens.puml")).isRegularFile();
    }

    @Test
    @DisplayName("finds nothing to complain about in the chart")
    void shouldFindNothing() {
        final List<String> findings = new ArrayList<>();
        system.path("findings").forEach(finding -> findings.add(finding.path("code").asText() + " "
            + finding.path("category").asText() + " " + finding.path("subject").asText()));

        assertThat(findings).as("findings of the operations view about the own chart")
            .noneMatch(finding -> finding.matches("DDDLENS-1[6-8][0-9] .*"));
    }

    @Test
    @DisplayName("draws the trees of resources of the own chart as before")
    void shouldShowTheTreesInTheGallery() throws IOException {
        final Path trees = WORK.resolve("trees");
        Files.createDirectories(trees);
        try (Stream<Path> old = Files.list(trees)) {
            for (final Path file : old.toList()) {
                Files.delete(file);
            }
        }
        try (Stream<Path> files = Files.list(output)) {
            for (final Path file : files.filter(file -> file.getFileName().toString().startsWith("deployment-"))
                .toList()) {
                // the commit, the place of the copy and the version of the chart change with every state; the golden
                // files keep the rest. The version of the chart equals the one of dddlens in a release, where the
                // placeholder of the dddlens version would otherwise take its place
                Files.writeString(trees.resolve(file.getFileName()), Files.readString(file, StandardCharsets.UTF_8)
                    .replaceAll("HEAD \\([0-9a-f]{7,40}\\)", "HEAD")
                    .replaceAll("(Chart: dddlens )[^;\\]]+", "$1(chart version)")
                    .replaceAll("(\\*\\*dddlens )[^*]+(\\*\\*)", "$1(chart version)$2")
                    .replaceAll("file:///[^\\]\\s]*@HEAD/", "file:///dddlens/"), StandardCharsets.UTF_8);
            }
        }

        GoldenFiles.assertMatches(trees, Path.of("src/test/resources/golden/self-deployment"), "self deployment",
            Set.of(".nomnoml", ".puml"));
    }

    private static String slashes(final Path path) {
        return path.toString().replace('\\', '/');
    }
}
