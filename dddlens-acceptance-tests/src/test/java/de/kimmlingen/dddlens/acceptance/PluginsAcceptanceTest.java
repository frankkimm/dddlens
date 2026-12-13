package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.adapter.in.cli.DddlensCommand;
import de.kimmlingen.dddlens.adapter.in.cli.PluginChoice;
import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionInfo;
import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionOrigin;
import de.kimmlingen.dddlens.application.rolemodel.model.PluginSettings;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRequest;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import de.kimmlingen.dddlens.spi.ExtensionException;
import de.kimmlingen.dddlens.spi.SpiVersion;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Extensions of the user in jars of their own: the example extension recognises the invented annotations
 * of a company library as endpoints and writes a further export; it takes effect through the workspace file and the
 * command line, and faulty extensions end the run with a clear message.
 */
@DisplayName("Extensions of the user")
class PluginsAcceptanceTest {

    private static final String TECHNOLOGY_SERVICE = "META-INF/services/de.kimmlingen.dddlens.adapter.out.java.api"
        + ".JavaTechnology";

    private static final String EXPORT_SERVICE = "META-INF/services/de.kimmlingen.dddlens.spi.ExportExtension";

    private static Path folder;

    private static Path config;

    @BeforeAll
    static void prepare() throws IOException {
        folder = Examples.output("plugins");
        Files.createDirectories(folder);
        config = Examples.classes("order-acme").getParent().getParent().resolve("dddlens.yaml").toAbsolutePath();
    }

    @Test
    @DisplayName("the extension of the workspace file recognises the endpoints, writes its export and is named")
    void shouldTakeTheExtensionOfTheWorkspaceFile() throws IOException {
        final Path workspace = workspace("workspace", """
            plugins:
              load:
                - artifact: com.example.examples:acme-plugin:1.0
                  repository: https://repo.example.com/maven2
            """);
        final DddlensRunner runner = new DddlensRunner(ExampleArtifactResolution.examples(),
            DddlensRunner.plugins(workspace));

        final WorkspaceResult result = runner.runWorkspace().execute(new RunWorkspaceCommand(workspace, null, null,
            null));

        assertThat(result.successful()).isTrue();
        assertThat(runner.extensions()).filteredOn(extension -> extension.id().equals("acme-routes"))
            .extracting(ExtensionInfo::origin, ExtensionInfo::source, ExtensionInfo::version)
            .containsExactly(org.assertj.core.groups.Tuple.tuple(ExtensionOrigin.WORKSPACE,
                "com.example.examples:acme-plugin:1.0", "1.0.0"));
        final Path output = workspace.getParent().resolve("order-acme");
        assertThat(read(output.resolve("model.json"))).contains("\"id\": \"acme-routes\"",
            "\"origin\": \"workspace\"");
        assertThat(read(output.resolve("model.acme.txt"))).contains("endpoint POST /orders/place",
            "endpoint GET /orders/{id}", "com.example.shop.domain.Order AGGREGATE_ROOT");
        assertThat(read(output.resolve("report.md"))).contains("`acme-routes`", "`acme-text`", "workspace");
    }

    @Test
    @DisplayName("without the extension the annotations of the company library are no endpoints")
    void shouldRecogniseNothingWithoutTheExtension() throws IOException {
        final Path workspace = workspace("without", "");

        new DddlensRunner(ExampleArtifactResolution.examples()).runWorkspace().execute(new RunWorkspaceCommand(
            workspace, null, null, null));

        final Path output = workspace.getParent().resolve("order-acme");
        assertThat(read(output.resolve("model.json"))).doesNotContain("acme-routes");
        assertThat(output.resolve("model.acme.txt")).doesNotExist();
        assertThat(read(output.resolve("report.md"))).doesNotContain("acme-routes");
        assertThat(endpoints(new DddlensRunner(ExampleArtifactResolution.examples()))).isEmpty();
        assertThat(endpoints(runner(jar("routes.jar", Map.of(TECHNOLOGY_SERVICE,
            "com.example.acme.dddlens.AcmeRoutesTechnology")), Set.of())))
            .containsExactly("POST /orders/place", "GET /orders/{id}");
    }

    @Test
    @DisplayName("the jar of --plugin works the same, and --disable-plugin switches a shipped extension off")
    void shouldTakeTheExtensionOfTheCommandLine() throws IOException {
        final Path workspace = workspace("command-line", "");
        final Path jar = jar("acme-plugin.jar", Map.of(TECHNOLOGY_SERVICE,
            "com.example.acme.dddlens.AcmeRoutesTechnology",
            EXPORT_SERVICE, "com.example.acme.dddlens.AcmeTextExport"));
        final StringWriter out = new StringWriter();
        final StringWriter err = new StringWriter();
        final PluginChoice choice = new PluginChoice();
        final Runner runner = new Runner(choice);

        final int code = DddlensCommand.execute(new String[] {"run", workspace.toString(), "--plugin", jar.toString(),
            "--disable-plugin", "java-kafka"}, new PrintWriter(out, true), new PrintWriter(err, true),
            () -> runner.get().runWorkspace(), () -> runner.get().compareModels(),
            () -> runner.get().compareWorkspace(), () -> runner.get().analyzeWorkspace(),
            () -> runner.get().compareCodeStates(), () -> runner.get().clearCopies(), choice,
            () -> runner.get().extensions());

        assertThat(code).as(err.toString()).isZero();
        assertThat(runner.get().extensions()).filteredOn(extension -> extension.id().equals("acme-routes"))
            .extracting(ExtensionInfo::origin).containsExactly(ExtensionOrigin.COMMAND_LINE);
        assertThat(runner.get().extensions()).filteredOn(extension -> extension.id().equals("java-kafka"))
            .extracting(ExtensionInfo::enabled).containsExactly(false);
        final Path output = workspace.getParent().resolve("order-acme");
        assertThat(read(output.resolve("model.json"))).contains("\"origin\": \"command-line\"");
        assertThat(read(output.resolve("model.acme.txt"))).contains("endpoint POST /orders/place");
        assertThat(read(output.resolve("report.md"))).contains("`java-kafka`", "switched off");
    }

    @Test
    @DisplayName("--version names the extensions with version, origin and state")
    void shouldNameTheExtensionsWithTheVersion() {
        final StringWriter out = new StringWriter();

        DddlensCommand.execute(new String[] {"--version"}, new PrintWriter(out, true), new PrintWriter(
            new StringWriter(), true), () -> null, () -> null, () -> null, () -> null, () -> null, () -> null,
            new PluginChoice(), () -> new DddlensRunner(ExampleArtifactResolution.examples()).extensions());

        assertThat(out.toString()).contains("extensions:", "java (language)", "java-kafka (technology)",
            "java-zeebe (technology)", "process-zeebe (process-model)",
            "json (export)", "built-in");
    }

    @Test
    @DisplayName("an extension built for another version of the extension points ends the run with both versions")
    void shouldRefuseAnotherVersionOfTheExtensionPoints() throws IOException {
        final Path jar = jar("old-spi.jar", Map.of(TECHNOLOGY_SERVICE,
            "com.example.acme.dddlens.faulty.OldSpiTechnology"));

        assertThatThrownBy(() -> runner(jar, Set.of())).isInstanceOf(ExtensionException.class)
            .hasMessageContaining("acme-old").hasMessageContaining("0.0").hasMessageContaining(SpiVersion.CURRENT);
    }

    @Test
    @DisplayName("two extensions with one identifier end the run with both origins")
    void shouldRefuseTwoExtensionsWithOneIdentifier() throws IOException {
        final Path jar = jar("duplicate.jar", Map.of(TECHNOLOGY_SERVICE,
            "com.example.acme.dddlens.faulty.DuplicateTechnology"));

        assertThatThrownBy(() -> runner(jar, Set.of())).isInstanceOf(ExtensionException.class)
            .hasMessageContaining("two extensions with the identifier java-jaxrs").hasMessageContaining("built-in")
            .hasMessageContaining("command-line");
    }

    @Test
    @DisplayName("an unknown identifier to switch off ends the run and names the known ones")
    void shouldRefuseAnUnknownIdentifierToSwitchOff() {
        assertThatThrownBy(() -> new DddlensRunner(ExampleArtifactResolution.examples(), new PluginSettings(null,
            Set.of("java-kafkaa")))).isInstanceOf(ExtensionException.class)
            .hasMessageContaining("java-kafkaa").hasMessageContaining("java-kafka,");
    }

    @Test
    @DisplayName("an extension that fails ends the run with its identifier and the cause, nothing is left out")
    void shouldEndTheRunWhenAnExtensionFails() throws IOException {
        final Path jar = jar("failing.jar", Map.of(TECHNOLOGY_SERVICE,
            "com.example.acme.dddlens.faulty.FailingTechnology"));
        final DddlensRunner runner = runner(jar, Set.of());

        assertThatThrownBy(() -> runner.run(request("failing"))).isInstanceOf(ExtensionException.class)
            .hasMessageContaining("acme-failing").hasMessageContaining("broken on purpose");
    }

    @Test
    @DisplayName("two extensions that describe one endpoint differently give a finding; the first one counts")
    void shouldReportDifferingDescriptions() throws IOException {
        final Path jar = jar("conflicting.jar", Map.of(TECHNOLOGY_SERVICE,
            "com.example.acme.dddlens.AcmeRoutesTechnology\ncom.example.acme.dddlens.faulty.ConflictingTechnology"));

        final DddlensRunner runner = runner(jar, Set.of());

        runner.run(request("conflicting"));

        assertThat(read(folder.resolve("conflicting/report.md"))).contains("DDDLENS-135", "acme-conflicting",
            "acme-routes", "OrderRoutes.place", "POST /elsewhere/place and POST /orders/place");
        assertThat(endpoints(runner)).containsExactly("POST /elsewhere/place", "POST /elsewhere/read");
    }

    private static DddlensRunner runner(final Path jar, final Set<String> disabled) {
        return new DddlensRunner(ExampleArtifactResolution.examples(), new PluginSettings(List.of(
            new PluginSettings.Plugin(jar.toString(), null, ExtensionOrigin.COMMAND_LINE)), disabled));
    }

    private static List<String> endpoints(final DddlensRunner runner) {
        return runner.buildModel(request("model")).model().adapters().inbound().stream()
            .flatMap(adapter -> adapter.endpoints().stream()).filter(operation -> operation.http() != null)
            .map(operation -> operation.http().method() + " " + operation.http().path()).toList();
    }

    private static DddlensRequest request(final String output) {
        return new DddlensRequest(config, List.of(Examples.classes("order-acme")), Examples.classpath(),
            folder.resolve(output), false);
    }

    private static Path workspace(final String name, final String plugins) throws IOException {
        final Path directory = folder.resolve(name);
        Files.createDirectories(directory);
        return Files.writeString(directory.resolve("dddlens-workspace.yaml"), """
            version: 1
            applications:
              - name: order-acme
                analysis: com.example.examples:order-acme:1.0
                config: %s
            %s""".formatted(config.toString().replace('\\', '/'), plugins), StandardCharsets.UTF_8);
    }

    /**
     * Puts the classes of the example extension into a jar with the given entries of {@code META-INF/services}, so
     * that each test loads exactly the extensions it names.
     */
    private static Path jar(final String name, final Map<String, String> services) throws IOException {
        final Path classes = Examples.classes("acme-plugin");
        final Path jar = folder.resolve(name);
        try (OutputStream file = Files.newOutputStream(jar); JarOutputStream out = new JarOutputStream(file);
                Stream<Path> files = Files.walk(classes)) {
            for (final Path path : files.filter(Files::isRegularFile).sorted().toList()) {
                final String entry = classes.relativize(path).toString().replace('\\', '/');
                if (entry.startsWith("META-INF/services/")) {
                    continue;
                }
                out.putNextEntry(new JarEntry(entry));
                out.write(Files.readAllBytes(path));
                out.closeEntry();
            }
            for (final Map.Entry<String, String> service : services.entrySet()) {
                out.putNextEntry(new JarEntry(service.getKey()));
                out.write((service.getValue() + "\n").getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        return jar;
    }

    private static String read(final Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    /** The runner of the command line: wired once the arguments are read, as the command line does it. */
    private static final class Runner implements Supplier<DddlensRunner> {

        private final PluginChoice choice;

        private DddlensRunner wired;

        Runner(final PluginChoice choice) {
            this.choice = choice;
        }

        @Override
        public DddlensRunner get() {
            if (wired == null) {
                final PluginSettings workspace = choice.workspace() == null ? PluginSettings.NONE
                    : DddlensRunner.plugins(choice.workspace());
                wired = new DddlensRunner(ExampleArtifactResolution.examples(), workspace.and(choice.commandLine()));
            }
            return wired;
        }
    }
}
