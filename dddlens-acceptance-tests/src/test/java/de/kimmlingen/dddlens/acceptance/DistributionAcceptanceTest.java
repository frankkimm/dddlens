package de.kimmlingen.dddlens.acceptance;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The ways dddlens reaches its users without network access, run as a user runs them, each in a process of its own
 * with a folder of the user of its own ({@code user.home}: Maven settings, local repository, central folder):
 * <ul>
 *   <li>the start artifact in a company network that reaches only a Maven repository: a mirror for everything in the
 *       Maven settings leads to the repository the build of {@code dddlens-image} fills; the first start loads the
 *       libraries from there, a later start needs no repository;</li>
 *   <li>the offline archive {@code dddlens-<version>-full.zip}: unpacked on a computer whose only Maven repository
 *       cannot be reached, its {@code bin/dddlens} starts the command line and the web UI, renderers included, and
 *       downloads nothing.</li>
 * </ul>
 * The workspace documents a service with a BPMN model from its sources, with images: the renderers of PlantUML and of
 * BPMN load as well.
 */
@Tag("slow")
@DisplayName("Distribution without network access: start artifact and offline archive")
class DistributionAcceptanceTest {

    private static final Path ROOT = Path.of("..").toAbsolutePath().normalize();

    private static final Path IMAGE = ROOT.resolve("dddlens-image/target");

    private static final String UNREACHABLE = "http://127.0.0.1:9/unreachable";

    @TempDir
    private Path folder;

    @Test
    @DisplayName("the start artifact loads the libraries through the mirror at the first start and starts later "
        + "without it")
    void shouldStartThroughTheMirrorAndLaterWithoutIt() throws Exception {
        final Path user = user("user", IMAGE.resolve("repository").toUri().toString());
        final Path workspace = workspace();
        final Path launcher = launcher();

        final Run first = run(List.of(java(), "-Duser.home=" + user, "-jar", launcher.toString(), "run",
            workspace.toString()), workspace.getParent());
        assertThat(first.exit()).as(first.output()).isZero();
        assertThat(user.resolve(".m2/repository/de/kimmlingen/dddlens/dddlens-cli")).isDirectory();
        assertImages(workspace.getParent());

        final Run ui = run(List.of(java(), "-Duser.home=" + user, "-jar", launcher.toString(), "ui",
            workspace.toString(), "--run-only"), workspace.getParent());
        assertThat(ui.exit()).as(ui.output()).isZero();
        assertThat(user.resolve(".m2/repository/de/kimmlingen/dddlens/dddlens-ui")).isDirectory();

        settings(user, UNREACHABLE);
        final Run later = run(List.of(java(), "-Duser.home=" + user, "-jar", launcher.toString(), "run",
            workspace.toString()), workspace.getParent());
        assertThat(later.exit()).as(later.output()).isZero();

        final Run help = run(List.of(java(), "-Duser.home=" + user, "-jar", launcher.toString()), folder);
        assertThat(help.exit()).isEqualTo(2);
        assertThat(help.output()).contains("Usage: java -jar dddlens-", "  ui ", "  run ");
    }

    @Test
    @DisplayName("the start artifact names the missing library and the repository asked")
    void shouldNameTheMissingLibrary() throws Exception {
        final Path user = user("user", Files.createDirectories(folder.resolve("empty")).toUri().toString());

        final Run run = run(List.of(java(), "-Duser.home=" + user, "-jar", launcher().toString(), "--version"),
            folder);

        assertThat(run.exit()).isEqualTo(1);
        assertThat(run.output()).contains("dddlens cannot load the libraries of de.kimmlingen.dddlens:dddlens-cli:",
            "company (", "-full.zip");
    }

    @Test
    @DisplayName("the offline archive starts command line and web UI without network, downloads nothing and brings "
        + "Helm for every platform")
    void shouldStartTheOfflineArchiveWithoutNetwork() throws Exception {
        final Path archive = unpack();
        final Path user = user("user", UNREACHABLE);
        final Path workspace = workspace();

        final Run run = script(archive, user, List.of("run", workspace.toString()), workspace.getParent());
        assertThat(run.exit()).as(run.output()).isZero();
        assertImages(workspace.getParent());

        final Run ui = script(archive, user, List.of("ui", workspace.toString(), "--run-only"),
            workspace.getParent());
        assertThat(ui.exit()).as(ui.output()).isZero();

        assertThat(jars(user.resolve(".m2/repository"))).as("downloaded into the local repository").isEmpty();
        final Path helm = archive.resolve("repository/com/marcnuri/helm-java");
        for (final String platform : List.of("linux-amd64", "linux-arm64", "darwin-amd64", "darwin-arm64",
            "windows-amd64")) {
            assertThat(jars(helm.resolve(platform))).as(platform).hasSize(1);
        }
        assertThat(archive.resolve("README.txt")).content().contains("bin/dddlens ui").doesNotContain("${");
        assertThat(archive.resolve("LICENSE")).isRegularFile();
    }

    /** Exit code and output of a process. */
    private record Run(int exit, String output) {
    }

    private static String java() {
        return Path.of(System.getProperty("java.home"), "bin", "java").toString();
    }

    private static Path launcher() throws IOException {
        try (Stream<Path> files = Files.list(ROOT.resolve("dddlens-launcher/target"))) {
            return files.filter(file -> file.getFileName().toString().matches("dddlens-[0-9].*\\.jar")).findFirst()
                .orElseThrow(() -> new IllegalStateException("no start artifact in dddlens-launcher/target"));
        }
    }

    /** A folder of the user with Maven settings whose mirror sends everything to one repository. */
    private Path user(final String name, final String mirror) throws IOException {
        final Path user = Files.createDirectories(folder.resolve(name));
        settings(user, mirror);
        return user;
    }

    private static void settings(final Path user, final String mirror) throws IOException {
        Files.createDirectories(user.resolve(".m2"));
        // the build has snapshot versions, which Maven Central never serves: the repository of the company is named
        // with snapshots as well, so that the mirror takes them, too
        Files.writeString(user.resolve(".m2/settings.xml"), """
            <settings>
              <mirrors>
                <mirror><id>company</id><mirrorOf>*</mirrorOf><url>%1$s</url></mirror>
              </mirrors>
              <profiles>
                <profile>
                  <id>company</id>
                  <repositories>
                    <repository>
                      <id>company-snapshots</id><url>%1$s</url><snapshots><enabled>true</enabled></snapshots>
                    </repository>
                  </repositories>
                </profile>
              </profiles>
              <activeProfiles><activeProfile>company</activeProfile></activeProfiles>
            </settings>
            """.formatted(mirror), StandardCharsets.UTF_8);
    }

    /**
     * A workspace with the shipping service of the examples, read from its sources, with images of its diagrams and
     * of its BPMN model.
     */
    private Path workspace() throws IOException {
        final Path workspace = Files.createDirectories(folder.resolve("workspace"));
        final Path example = ROOT.resolve("dddlens-examples/process-annotation");
        final String config = Files.readString(example.resolve("dddlens.yaml"), StandardCharsets.UTF_8)
            .replace("  formats: [nomnoml, plantuml, html]   # without svg: no images, no renderers needed",
                "  formats: [plantuml, html, svg]\n  svg: { sources: [plantuml] }");
        assertThat(config).contains("formats: [plantuml, html, svg]");
        Files.writeString(workspace.resolve("shipping.yaml"), config, StandardCharsets.UTF_8);
        final Path file = workspace.resolve("dddlens-workspace.yaml");
        Files.writeString(file, """
            version: 1
            applications:
              - name: shipping
                version: 1.0.0
                directory: %s
                source: sources
                config: shipping.yaml
                output: target/shipping
            """.formatted(example.toString().replace('\\', '/')), StandardCharsets.UTF_8);
        return file;
    }

    /** The images of the diagrams (PlantUML) and of the BPMN model were rendered. */
    private static void assertImages(final Path workspace) throws IOException {
        final List<String> images = new ArrayList<>();
        try (Stream<Path> files = Files.walk(workspace.resolve("target/shipping"))) {
            files.filter(file -> file.getFileName().toString().endsWith(".svg"))
                .forEach(file -> images.add(workspace.relativize(file).toString().replace('\\', '/')));
        }
        assertThat(images).as("images").isNotEmpty();
        assertThat(images).as("image of the BPMN model").anyMatch(image -> image.toLowerCase(Locale.ROOT)
            .contains("shipping") && image.contains("process"));
    }

    private Path unpack() throws IOException {
        final Path zip;
        try (Stream<Path> files = Files.list(IMAGE)) {
            zip = files.filter(file -> file.getFileName().toString().endsWith("-full.zip")).findFirst()
                .orElseThrow(() -> new IllegalStateException("no offline archive in dddlens-image/target"));
        }
        final Path target = folder.resolve("archive");
        try (ZipFile archive = new ZipFile(zip.toFile())) {
            archive.stream().filter(entry -> !entry.isDirectory()).forEach(entry -> extract(archive, entry, target));
        }
        try (Stream<Path> roots = Files.list(target)) {
            return roots.findFirst().orElseThrow();
        }
    }

    private static void extract(final ZipFile archive, final ZipEntry entry, final Path target) {
        final Path file = target.resolve(entry.getName()).normalize();
        try (InputStream in = archive.getInputStream(entry)) {
            Files.createDirectories(file.getParent());
            Files.copy(in, file);
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
        if (entry.getName().endsWith("bin/dddlens")) {
            file.toFile().setExecutable(true, false);
        }
    }

    /** Runs bin/dddlens of the archive, with the folder of the user of the test. */
    private static Run script(final Path archive, final Path user, final List<String> args, final Path directory)
            throws IOException, InterruptedException {
        final boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
        final List<String> command = new ArrayList<>(windows
            ? List.of("cmd", "/c", archive.resolve("bin/dddlens.cmd").toString())
            : List.of("sh", archive.resolve("bin/dddlens").toString()));
        command.addAll(args);
        final ProcessBuilder builder = new ProcessBuilder(command).directory(directory.toFile())
            .redirectErrorStream(true);
        builder.environment().put("DDDLENS_OPTS", "-Duser.home=" + user);
        builder.environment().put("JAVA_HOME", System.getProperty("java.home"));
        builder.environment().remove("DDDLENS_HOME");
        return finish(builder.start());
    }

    private static Run run(final List<String> command, final Path directory) throws IOException, InterruptedException {
        final ProcessBuilder builder = new ProcessBuilder(command).directory(directory.toFile())
            .redirectErrorStream(true);
        builder.environment().remove("DDDLENS_HOME");
        return finish(builder.start());
    }

    private static Run finish(final Process process) throws IOException, InterruptedException {
        process.getOutputStream().close();
        final String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(process.waitFor(10, TimeUnit.MINUTES)).as("finished").isTrue();
        return new Run(process.exitValue(), output);
    }

    private static List<Path> jars(final Path folder) throws IOException {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(file -> file.getFileName().toString().endsWith(".jar")).toList();
        }
    }
}
