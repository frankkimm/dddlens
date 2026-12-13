package de.kimmlingen.dddlens.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import de.kimmlingen.dddlens.application.wizard.model.Wizard;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The wizard of the web UI: a workspace from a project folder without changing it, a first configuration from the
 * analysis, an application added to an existing workspace file with its comments, nothing written on a problem.
 */
@DisplayName("Wizard")
class WizardAcceptanceTest {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"))
        .toAbsolutePath().normalize();

    private final DddlensRunner runner = new DddlensRunner();

    private Path work;
    private Path project;
    private Path documentation;

    @BeforeEach
    void prepare() throws IOException {
        work = Files.createTempDirectory("dddlens-wizard-").toRealPath();
        project = work.resolve("order-adapters");
        copy(EXAMPLES.resolve("order-adapters/src"), project.resolve("src"));
        Files.copy(EXAMPLES.resolve("order-adapters/pom.xml"), project.resolve("pom.xml"));
        documentation = work.resolve("architecture");
    }

    @AfterEach
    void cleanUp() throws IOException {
        delete(work);
    }

    @Test
    @DisplayName("builds a workspace from a project folder read as source text and leaves the folder unchanged")
    void shouldBuildAWorkspaceWithoutTouchingTheProject() throws IOException {
        final Map<String, String> before = hashes(project);

        final Wizard.Inspection inspection = runner.inspectSources().execute(new Wizard.Sources(
            documentation.toString(), List.of(project.toString(), work.resolve("missing").toString())));

        assertThat(inspection.exists()).isFalse();
        assertThat(inspection.writable()).isTrue();
        assertThat(inspection.existing()).isFalse();
        final Wizard.Found found = inspection.projects().getFirst();
        assertThat(found.reachable()).isTrue();
        assertThat(found.maven()).isTrue();
        assertThat(found.kinds()).extracting(Wizard.Kind::kind).contains("MAVEN_BUILD", "SOURCES");
        assertThat(found.proposal().name()).isEqualTo("example-order-adapters");
        assertThat(found.proposal().configPlace()).isEqualTo("DOCUMENTATION");
        assertThat(inspection.projects().get(1).problem()).isEqualTo("NOT_FOUND");
        assertThat(inspection.projects().get(1).proposal()).isNull();

        final Wizard.Project sources = withKind(found.proposal(), "SOURCES", "orders");
        final Wizard.Saved saved = runner.saveWorkspace().execute(new Wizard.Save(documentation.toString(),
            List.of(sources), false, List.of()));

        assertThat(saved.problems()).isEmpty();
        assertThat(saved.applications()).containsExactly("orders");
        final Path workspace = documentation.resolve("dddlens-workspace.yaml");
        assertThat(Files.readString(workspace, StandardCharsets.UTF_8)).contains("name: orders", "source: sources",
            "directory: ../order-adapters", "config: orders.yaml", "output: out/orders");

        final Wizard.Analysis analysis = runner.generateConfiguration().execute("orders", null);

        assertThat(analysis.success()).as(analysis.stage() + " " + analysis.failure()).isTrue();
        assertThat(analysis.profile()).isNotBlank();
        assertThat(analysis.scopeTypes()).isPositive();
        assertThat(documentation.resolve("orders.yaml")).exists();
        assertThat(hashes(project)).isEqualTo(before);
    }

    @Test
    @DisplayName("proposes a frontend with its descriptions and prefixes and writes it into the workspace")
    void shouldProposeAndWriteAFrontend() throws IOException {
        // the order service listens on 8081, as the proxy of the web shop expects
        Files.createDirectories(project.resolve("src/main/resources"));
        Files.writeString(project.resolve("src/main/resources/application.properties"), "quarkus.http.port=8081\n",
            StandardCharsets.UTF_8);
        final Path shop = work.resolve("shop-web");
        copy(EXAMPLES.resolve("shop-web"), shop);

        final Wizard.Inspection inspection = runner.inspectSources().execute(new Wizard.Sources(
            documentation.toString(), List.of(project.toString(), shop.toString())));

        final Wizard.Found orders = inspection.projects().getFirst();
        final Wizard.FrontendEntry web = inspection.projects().get(1).frontend();
        assertThat(web).isNotNull();
        assertThat(web.framework()).isEqualTo("angular");
        assertThat(web.apis()).containsExactly("api/orders-api.yaml", "api/payment-api.yaml");
        assertThat(web.prefixes()).extracting(Wizard.Prefix::prefix, Wizard.Prefix::application).containsExactly(
            org.assertj.core.groups.Tuple.tuple("/api/orders-service", orders.proposal().name()),
            org.assertj.core.groups.Tuple.tuple("/api/payment-service", null));

        final Wizard.Saved saved = runner.saveWorkspace().execute(new Wizard.Save(documentation.toString(),
            List.of(withKind(orders.proposal(), "SOURCES", orders.proposal().name())), false, List.of(),
            List.of(web), List.of()));

        assertThat(saved.problems()).isEmpty();
        assertThat(Files.readString(documentation.resolve("dddlens-workspace.yaml"), StandardCharsets.UTF_8))
            .contains("frontends:", "name: shop-web", "directory: ../shop-web", "- ../shop-web/api/orders-api.yaml",
                "{ prefix: /api/orders-service, application: " + orders.proposal().name() + ", rewrite: \"\" }")
            .doesNotContain("/api/payment-service");
    }

    @Test
    @DisplayName("proposes the charts of a project with an environment per file of values and writes them")
    void shouldProposeAndWriteDeliveries() throws IOException {
        Files.createDirectories(project.resolve("helm/order/templates"));
        Files.writeString(project.resolve("helm/order/Chart.yaml"), "apiVersion: v2\nname: order\nversion: 1.0.0\n",
            StandardCharsets.UTF_8);
        Files.writeString(project.resolve("helm/order/values.yaml"), "replicas: 1\n", StandardCharsets.UTF_8);
        Files.writeString(project.resolve("helm/order/values-prod.yaml"), "replicas: 3\n", StandardCharsets.UTF_8);

        final Wizard.Inspection inspection = runner.inspectSources().execute(new Wizard.Sources(
            documentation.toString(), List.of(project.toString())));

        final Wizard.Found orders = inspection.projects().getFirst();
        final Wizard.DeploymentEntry delivery = orders.deployment();
        assertThat(delivery).isNotNull();
        assertThat(delivery.repository()).isEqualTo("../order-adapters");
        assertThat(delivery.ref()).isEqualTo("HEAD");
        assertThat(delivery.charts()).singleElement().satisfies(chart -> {
            assertThat(chart.path()).isEqualTo("helm/order");
            assertThat(chart.environments()).extracting(Wizard.EnvironmentEntry::name).containsExactly("prod");
        });

        final Wizard.Saved saved = runner.saveWorkspace().execute(new Wizard.Save(documentation.toString(),
            List.of(withKind(orders.proposal(), "SOURCES", "orders")), false, List.of(), List.of(),
            List.of(delivery)));

        assertThat(saved.problems()).isEmpty();
        assertThat(Files.readString(documentation.resolve("dddlens-workspace.yaml"), StandardCharsets.UTF_8))
            .contains("deployments:\n  sources:\n    - repository: ../order-adapters\n      ref: HEAD\n",
                "        - path: helm/order\n", "            - name: prod\n",
                "              values: [helm/order/values-prod.yaml]\n");
    }

    @Test
    @DisplayName("adds an application to an existing workspace file and keeps its comments")
    void shouldAddToAnExistingWorkspace() throws IOException {
        Files.createDirectories(documentation);
        final Path workspace = documentation.resolve("dddlens-workspace.yaml");
        final String existing = """
            # the architecture of our shop
            version: 1
            applications:
              # the first one
              - name: first
                directory: ../order-adapters   # kept as it is
                source: sources
            """;
        Files.writeString(workspace, existing, StandardCharsets.UTF_8);

        final Wizard.Inspection inspection = runner.inspectSources().execute(new Wizard.Sources(
            documentation.toString(), List.of(project.toString())));
        assertThat(inspection.existing()).isTrue();
        assertThat(inspection.taken()).containsExactly("first");

        final Wizard.Project second = withKind(inspection.projects().getFirst().proposal(), "SOURCES", "second");
        final Wizard.Saved saved = runner.saveWorkspace().execute(new Wizard.Save(documentation.toString(),
            List.of(second), false, List.of()));

        assertThat(saved.problems()).isEmpty();
        final String text = Files.readString(workspace, StandardCharsets.UTF_8);
        assertThat(text).startsWith(existing.strip());
        assertThat(text).contains("  - name: second");

        final Wizard.Project renamed = withKind(second, "SOURCES", "renamed");
        assertThat(runner.saveWorkspace().execute(new Wizard.Save(documentation.toString(), List.of(renamed), false,
            List.of("second"))).problems()).isEmpty();
        assertThat(Files.readString(workspace, StandardCharsets.UTF_8)).startsWith(existing.strip())
            .contains("  - name: renamed").doesNotContain("name: second");
    }

    @Test
    @DisplayName("writes nothing if a project has a problem")
    void shouldWriteNothingOnAProblem() throws IOException {
        final Wizard.Inspection inspection = runner.inspectSources().execute(new Wizard.Sources(
            documentation.toString(), List.of(project.toString())));
        final Wizard.Project wrong = withKind(inspection.projects().getFirst().proposal(), "MAVEN_BUILD", "a b");

        final Wizard.Saved saved = runner.saveWorkspace().execute(new Wizard.Save(documentation.toString(),
            List.of(new Wizard.Project(wrong.location(), wrong.kind(), wrong.name(), wrong.version(), null,
                wrong.analysed(), wrong.classpath(), wrong.configPlace(), wrong.configFile())), true, List.of()));

        assertThat(saved.workspaceFile()).isNull();
        assertThat(saved.problems()).extracting(Wizard.Problem::code)
            .contains("INVALID_NAME", "BUILD_COMMAND_MISSING");
        assertThat(documentation).doesNotExist();
    }

    private static Wizard.Project withKind(final Wizard.Project project, final String kind, final String name) {
        return new Wizard.Project(project.location(), kind, name, project.version(),
            "MAVEN_BUILD".equals(kind) ? project.buildCommand() : null, project.analysed(), project.classpath(),
            project.configPlace(), project.configFile());
    }

    private static Map<String, String> hashes(final Path directory) throws IOException {
        final Map<String, String> hashes = new TreeMap<>();
        try (Stream<Path> files = Files.walk(directory)) {
            for (final Path file : files.filter(Files::isRegularFile).toList()) {
                hashes.put(directory.relativize(file).toString(), hash(Files.readAllBytes(file)));
            }
        }
        return hashes;
    }

    private static String hash(final byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void copy(final Path from, final Path to) throws IOException {
        try (Stream<Path> paths = Files.walk(from)) {
            for (final Path path : paths.toList()) {
                final Path target = to.resolve(from.relativize(path).toString());
                if (Files.isDirectory(path)) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(path, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static void delete(final Path directory) throws IOException {
        if (directory != null && Files.exists(directory)) {
            final List<Path> paths = new ArrayList<>();
            try (Stream<Path> walk = Files.walk(directory)) {
                walk.sorted(Comparator.reverseOrder()).forEach(paths::add);
            }
            for (final Path path : paths) {
                path.toFile().setWritable(true);
                Files.delete(path);
            }
        }
    }
}
