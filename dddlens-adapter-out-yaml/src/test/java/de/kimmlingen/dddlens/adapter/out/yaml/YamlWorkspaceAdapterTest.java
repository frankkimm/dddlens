package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("YamlWorkspaceAdapter")
class YamlWorkspaceAdapterTest {

    private final YamlWorkspaceAdapter adapter = new YamlWorkspaceAdapter();

    @TempDir
    private Path dir;

    @Test
    @DisplayName("reads frontends with their descriptions of interfaces, prefixes and HTTP wrappers")
    void shouldReadFrontends() throws IOException {
        final Workspace workspace = adapter.load(write("""
            version: 1
            applications:
              - name: backend
                analysis: com.example:backend:1.0
            frontends:
              - name: web
                directory: ../web
                apis:
                  - ../backend/openapi.yaml
                  - artifact: com.example:backend-api:1.0
                  - url: https://example.com/openapi.json
                prefixes:
                  - { prefix: /api/, application: backend, rewrite: "" }
                httpWrappers:
                  - { class: HttpService, method: get, verb: get, url: 1 }
            """));

        final de.kimmlingen.dddlens.domain.workspace.Frontend web = workspace.frontends().getFirst();
        assertThat(web.directory()).isEqualTo(dir.resolve("../web").normalize());
        assertThat(web.apis()).extracting(api -> api.kind() + " " + api.location()).containsExactly(
            "FILE ../backend/openapi.yaml", "ARTIFACT com.example:backend-api:1.0",
            "URL https://example.com/openapi.json");
        assertThat(web.prefixes()).singleElement().satisfies(prefix -> {
            assertThat(prefix.prefix()).isEqualTo("/api");
            assertThat(prefix.rewrite()).isEmpty();
        });
        assertThat(web.httpWrappers()).singleElement().satisfies(wrapper -> {
            assertThat(wrapper.verb()).isEqualTo("GET");
            assertThat(wrapper.urlArgument()).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("reads the local repository of a frontend relative to the folder of the file")
    void shouldReadALocalRepositoryRelativeToTheFile() throws IOException {
        final Workspace workspace = adapter.load(write("""
            version: 1
            applications:
              - name: backend
                analysis: com.example:backend:1.0
            frontends:
              - name: web
                repository: { url: ../shop, commit: 0123456789abcdef0123456789abcdef01234567 }
                directory: src/web
            """));

        final de.kimmlingen.dddlens.domain.workspace.Frontend web = workspace.frontends().getFirst();
        assertThat(web.repository().url()).isEqualTo(dir.resolve("../shop").toAbsolutePath().normalize().toUri()
            .toString());
        assertThat(web.directory()).isEqualTo(Path.of("src/web"));
    }

    @Test
    @DisplayName("reads a complete workspace and resolves paths against the folder of the file")
    void shouldReadCompleteWorkspace() throws IOException {
        final Workspace workspace = adapter.load(write("""
            version: 1
            applications:
              - name: order-service
                version: 1.4.0
                analysis:
                  - com.example:order-domain
                  - com.example:order-application
                classpath:
                  - com.example:order-adapter-out-jpa
                  - com.example:shared-kernel:2.3.1
                config: ../order-service/dddlens/dddlens.yaml
                output: generated/order
                build:
                  directory: ../order-service
                  command: mvn install -DskipTests
                  timeout: 1h30m
                strict: true
            """));

        assertThat(workspace.file()).isEqualTo(dir.resolve("dddlens-workspace.yaml"));
        final Application order = workspace.applications().getFirst();
        assertThat(order.name()).isEqualTo("order-service");
        assertThat(order.resolvedAnalysis()).extracting(ArtifactCoordinate::toString)
            .containsExactly("com.example:order-domain:1.4.0", "com.example:order-application:1.4.0");
        assertThat(order.resolvedClasspath()).extracting(ArtifactCoordinate::toString)
            .containsExactly("com.example:order-adapter-out-jpa:1.4.0", "com.example:shared-kernel:2.3.1");
        assertThat(order.configFile()).isEqualTo(dir.getParent().resolve("order-service/dddlens/dddlens.yaml"));
        assertThat(order.output().directory()).isEqualTo(dir.resolve("generated/order"));
        assertThat(order.output().explicit()).isTrue();
        assertThat(order.build().directory()).isEqualTo(dir.getParent().resolve("order-service"));
        assertThat(order.build().command()).isEqualTo("mvn install -DskipTests");
        assertThat(order.build().timeout()).isEqualTo(Duration.ofMinutes(90));
        assertThat(order.strict()).isTrue();
    }

    @Test
    @DisplayName("reads the content of a workspace file that is not on disk as if it lay at the given place")
    void shouldParseTextAtGivenPlace() {
        final Path file = dir.resolve("history/dddlens-workspace.yaml");

        final Workspace workspace = adapter.parse(file, """
            version: 1
            applications:
              - name: order-service
                version: 1.0.0
                analysis:
                  - com.example:order-domain
            """);

        assertThat(workspace.file()).isEqualTo(file);
        assertThat(workspace.applications().getFirst().output().directory())
            .isEqualTo(dir.resolve("history/order-service"));
        assertThatThrownBy(() -> adapter.parse(file, "version: 1\napplications: [")).isInstanceOfSatisfying(
            DddlensException.class, e -> assertThat(e.code()).isEqualTo(DddlensException.INVALID_WORKSPACE));
    }

    @Test
    @DisplayName("takes configuration and output from the folder named after the application by default")
    void shouldApplyDefaults() throws IOException {
        final Workspace workspace = adapter.load(write("""
            version: 1
            applications:
              - name: billing
                analysis: com.example:billing-domain:2.0
            """));

        final Application billing = workspace.applications().getFirst();
        assertThat(billing.configFile()).isEqualTo(dir.resolve("billing/dddlens.yaml"));
        assertThat(billing.output().directory()).isEqualTo(dir.resolve("billing"));
        assertThat(billing.output().explicit()).isFalse();
        assertThat(billing.build()).isNull();
        assertThat(billing.strict()).isFalse();
        assertThat(billing.classpath()).isEmpty();
        assertThat(billing.basePackage()).isNull();
    }

    @Test
    @DisplayName("reads the base package the analysis of an application takes")
    void shouldReadBasePackage() throws IOException {
        final Workspace workspace = adapter.load(write("""
            version: 1
            applications:
              - name: billing
                analysis: com.example:billing-domain:2.0
                basePackage: " com.example.billing "
            """));

        assertThat(workspace.applications().getFirst().basePackage()).isEqualTo("com.example.billing");
    }

    @Test
    @DisplayName("reads the modules of a project that are left out")
    void shouldReadExcludedModules() throws IOException {
        Files.createDirectories(dir.resolve("billing"));
        final Workspace workspace = adapter.load(write("""
            version: 1
            applications:
              - name: billing
                directory: billing
                output: out/billing
                excludeModules: [experimental, " sandbox "]
              - name: order
                analysis: com.example:order-domain:2.0
            """));

        assertThat(workspace.applications().getFirst().project().excluded()).containsExactly("experimental", "sandbox");
        assertThat(workspace.applications().getFirst().project().excludes("experimental")).isTrue();
        assertThat(workspace.applications().get(1).project().excludes("experimental")).isFalse();
    }

    @Test
    @DisplayName("reports an unknown key with line and column")
    void shouldReportUnknownKey() throws IOException {
        final Path file = write("""
            version: 1
            applications:
              - name: billing
                analysis: com.example:billing-domain:2.0
                ouptut: billing-docs
            """);

        assertThatThrownBy(() -> adapter.load(file)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-004").hasMessageContaining("at line ")
            .hasMessageContaining("(applications[0].ouptut): unknown key 'ouptut'");
    }

    @Test
    @DisplayName("reports a key given twice in an application with line and key")
    void shouldReportDuplicateKey() throws IOException {
        final Path file = write("""
            version: 1
            applications:
              - name: billing
                analysis: com.example:billing-domain:2.0
                name: invoicing
            """);

        assertThatThrownBy(() -> adapter.load(file)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-004").hasMessageContaining("at line 5")
            .hasMessageContaining("key 'name' is given twice in the same section");
    }

    @Test
    @DisplayName("reports a missing mandatory key")
    void shouldReportMissingKey() throws IOException {
        final Path file = write("""
            version: 1
            applications:
              - name: billing
            """);

        assertThatThrownBy(() -> adapter.load(file)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-004").hasMessageContaining("analysis");
    }

    @Test
    @DisplayName("reports a duplicate name at the entry that repeats it")
    void shouldReportDuplicateName() throws IOException {
        final Path file = write("""
            version: 1
            applications:
              - name: billing
                analysis: g:a:1
                output: one
              - name: billing
                analysis: g:b:1
                output: two
            """);

        assertThatThrownBy(() -> adapter.load(file)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("line 6, column 5").hasMessageContaining("billing: the name is used more than once");
    }

    @Test
    @DisplayName("reports an artifact without version at its application")
    void shouldReportMissingVersion() throws IOException {
        final Path file = write("""
            version: 1
            applications:
              - name: order
                analysis: g:a:1
              - name: billing
                analysis: g:b
            """);

        assertThatThrownBy(() -> adapter.load(file)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("line 5, column 5").hasMessageContaining("applications[1]")
            .hasMessageContaining("g:b of application billing has no version");
    }

    @Test
    @DisplayName("reports an invalid duration, an invalid coordinate and an unsupported version")
    void shouldReportInvalidValues() throws IOException {
        final Path duration = write("""
            version: 1
            applications:
              - name: order
                analysis: g:a:1
                build: { directory: ., command: mvn, timeout: soon }
            """);
        assertThatThrownBy(() -> adapter.load(duration)).hasMessageContaining("invalid duration 'soon'");

        final Path coordinate = write("""
            version: 1
            applications:
              - name: order
                analysis: g:a:1:jar
            """);
        assertThatThrownBy(() -> adapter.load(coordinate)).hasMessageContaining("g:a:1:jar");

        final Path version = write("""
            version: 2
            applications:
              - name: order
                analysis: g:a:1
            """);
        assertThatThrownBy(() -> adapter.load(version)).hasMessageContaining("unsupported format version 2");
    }

    @Test
    @DisplayName("reports a missing file and invalid YAML")
    void shouldReportMissingFileAndInvalidYaml() throws IOException {
        assertThatThrownBy(() -> adapter.load(dir.resolve("missing.yaml")))
            .isInstanceOf(DddlensException.class).hasMessageContaining("not found");

        final Path broken = write("version: [1\n");
        assertThatThrownBy(() -> adapter.load(broken)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-004").hasMessageContaining("line");

        final Path empty = write("""
            version: 1
            applications: []
            """);
        assertThatThrownBy(() -> adapter.load(empty)).hasMessageContaining("at least one application");
    }

    @ParameterizedTest
    @ValueSource(strings = {"90s", "20m", "1h", "1h30m"})
    @DisplayName("parses time limits in seconds, minutes and hours")
    void shouldParseDurations(final String text) {
        assertThat(YamlWorkspaceAdapter.duration(text)).isPositive();
        assertThat(YamlWorkspaceAdapter.duration(null)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "20", "m20", "20 m", "20d", "1h 30m"})
    @DisplayName("rejects other forms of time limits")
    void shouldRejectInvalidDurations(final String text) {
        assertThatThrownBy(() -> YamlWorkspaceAdapter.duration(text)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("reads a configuration in the repository of the application with the prefix repo:")
    void shouldReadConfigurationInTheRepository() throws IOException {
        final Workspace workspace = adapter.load(write("""
            version: 1
            checkouts: copies
            applications:
              - name: fetched
                repository: { url: "https://git.example.com/shop/order.git", tag: v1 }
                config: repo:src/dddlens/dddlens.yaml
              - name: local
                directory: ../order
                config: "repo: dddlens.yaml"
              - name: beside
                directory: ../order
                config: config/dddlens.yaml
            """));

        final Path copy = dir.resolve("copies").resolve(workspace.applications().getFirst().project().repository()
            .checkoutPath());
        assertThat(workspace.applications()).extracting(Application::configFile).containsExactly(
            copy.resolve("src/dddlens/dddlens.yaml").normalize(), dir.resolve("../order/dddlens.yaml").normalize(),
            dir.resolve("config/dddlens.yaml").normalize());
    }

    @ParameterizedTest
    @ValueSource(strings = {"repo:", "repo:/etc/dddlens.yaml"})
    @DisplayName("rejects repo: without a relative path or without a repository")
    void shouldRejectInvalidConfigurationInTheRepository(final String config) throws IOException {
        final Path file = write("version: 1\napplications:\n  - name: order\n    directory: ../order\n"
            + "    config: \"" + config + "\"\n");

        assertThatThrownBy(() -> adapter.load(file)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("needs a relative path in the repository");
        final Path withoutProject = write("version: 1\napplications:\n  - name: order\n"
            + "    analysis: com.example:order:1.0\n    config: repo:dddlens.yaml\n");
        assertThatThrownBy(() -> adapter.load(withoutProject)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("needs a repository or a directory");
    }

    private Path write(final String content) throws IOException {
        return Files.writeString(dir.resolve("dddlens-workspace.yaml"), content, StandardCharsets.UTF_8);
    }
}
