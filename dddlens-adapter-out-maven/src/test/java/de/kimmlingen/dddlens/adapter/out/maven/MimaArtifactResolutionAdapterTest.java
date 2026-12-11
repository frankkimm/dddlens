package de.kimmlingen.dddlens.adapter.out.maven;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Resolves against a local repository built in the test, offline, with a settings file of its own.
 */
@DisplayName("MimaArtifactResolutionAdapter")
class MimaArtifactResolutionAdapterTest {

    private static final String GROUP = "com.example.test";

    private final MimaArtifactResolutionAdapter adapter = new MimaArtifactResolutionAdapter();

    @TempDir
    private Path dir;

    private RepositorySettings settings;

    @BeforeEach
    void createRepository() throws IOException {
        final Path repository = dir.resolve("repo");
        artifact(repository, "app", "1.0", dependency("lib", "1.0", "compile")
            + dependency("prov", "1.0", "provided") + dependency("testlib", "1.0", "test"));
        artifact(repository, "lib", "1.0", dependency("util", "1.0", "runtime"));
        artifact(repository, "util", "1.0", "");
        artifact(repository, "prov", "1.0", "");
        artifact(repository, "testlib", "1.0", "");
        artifact(repository, "extra", "2.0", "");
        final Path settingsFile = Files.writeString(dir.resolve("settings.xml"), """
            <settings>
              <offline>true</offline>
            </settings>
            """, StandardCharsets.UTF_8);
        settings = new RepositorySettings(repository, settingsFile);
    }

    @Test
    @DisplayName("resolves the analysed archives and the compile and runtime dependencies in tree order")
    void shouldResolveTransitively() {
        final AnalysisInput input = adapter.resolve(List.of(coordinate("app:1.0")),
            List.of(coordinate("extra:2.0")), settings);

        assertThat(input.analysisEntries()).extracting(MimaArtifactResolutionAdapterTest::name)
            .containsExactly("app-1.0.jar");
        assertThat(input.classpath()).extracting(MimaArtifactResolutionAdapterTest::name)
            .containsExactly("lib-1.0.jar", "util-1.0.jar", "extra-2.0.jar");
    }

    @Test
    @DisplayName("keeps the order of the analysed archives and leaves them out of the class path")
    void shouldKeepAnalysedOrder() {
        final AnalysisInput input = adapter.resolve(List.of(coordinate("lib:1.0"), coordinate("app:1.0")),
            List.of(), settings);

        assertThat(input.analysisEntries()).extracting(MimaArtifactResolutionAdapterTest::name)
            .containsExactly("lib-1.0.jar", "app-1.0.jar");
        assertThat(input.classpath()).extracting(MimaArtifactResolutionAdapterTest::name)
            .containsExactly("util-1.0.jar");
    }

    @Test
    @DisplayName("applies the dependency management of the requested artifacts, including imported BOMs")
    void shouldApplyDependencyManagement() throws IOException {
        final Path repository = settings.localRepository();
        artifact(repository, "util", "2.0", "");
        pom(repository, "bom", "1.0", "pom", "", "<dependencyManagement><dependencies>"
            + dependency("util", "2.0", "compile") + "</dependencies></dependencyManagement>");
        pom(repository, "managed-app", "1.0", "jar", dependency("lib", "1.0", "compile"),
            "<dependencyManagement><dependencies><dependency><groupId>" + GROUP + "</groupId>"
                + "<artifactId>bom</artifactId><version>1.0</version><type>pom</type><scope>import</scope>"
                + "</dependency></dependencies></dependencyManagement>");
        jar(repository, "managed-app", "1.0");

        final AnalysisInput input = adapter.resolve(List.of(coordinate("managed-app:1.0")), List.of(), settings);

        assertThat(input.classpath()).extracting(MimaArtifactResolutionAdapterTest::name)
            .containsExactly("lib-1.0.jar", "util-2.0.jar");
    }

    @Test
    @DisplayName("leaves dependencies of type pom out of the class path and keeps what they bring")
    void shouldLeavePomDependenciesOut() throws IOException {
        final Path repository = settings.localRepository();
        pom(repository, "bundle", "1.0", "pom", dependency("util", "1.0", "compile"), "");
        pom(repository, "bundled-app", "1.0", "jar", "<dependency><groupId>" + GROUP + "</groupId>"
            + "<artifactId>bundle</artifactId><version>1.0</version><type>pom</type></dependency>", "");
        jar(repository, "bundled-app", "1.0");

        final AnalysisInput input = adapter.resolve(List.of(coordinate("bundled-app:1.0")), List.of(), settings);

        assertThat(input.classpath()).extracting(MimaArtifactResolutionAdapterTest::name)
            .containsExactly("util-1.0.jar");
    }

    @Test
    @DisplayName("names the coordinates that cannot be resolved")
    void shouldNameUnresolvableCoordinates() {
        assertThatThrownBy(() -> adapter.resolve(List.of(coordinate("app:1.0")),
            List.of(coordinate("missing:1.0")), settings))
            .isInstanceOf(DddlensException.class).hasMessageContaining("DDDLENS-005")
            .hasMessageContaining("com.example.test:missing");
    }

    @Test
    @DisplayName("reports a failing runtime as unresolvable")
    void shouldReportRuntimeFailure() {
        final MimaArtifactResolutionAdapter failing = new MimaArtifactResolutionAdapter(() -> {
            throw new IllegalStateException("no runtime");
        });

        assertThatThrownBy(() -> failing.resolve(List.of(coordinate("app:1.0")), List.of(), settings))
            .isInstanceOf(DddlensException.class).hasMessageContaining("DDDLENS-005")
            .hasMessageContaining("no runtime");
    }

    private static ArtifactCoordinate coordinate(final String artifactAndVersion) {
        return ArtifactCoordinate.parse(GROUP + ":" + artifactAndVersion);
    }

    private static String name(final Path path) {
        return path.getFileName().toString();
    }

    private static String dependency(final String artifactId, final String version, final String scope) {
        return "<dependency><groupId>" + GROUP + "</groupId><artifactId>" + artifactId + "</artifactId><version>"
            + version + "</version><scope>" + scope + "</scope></dependency>";
    }

    private static void artifact(final Path repository, final String artifactId, final String version,
            final String dependencies) throws IOException {
        pom(repository, artifactId, version, "jar", dependencies, "");
        jar(repository, artifactId, version);
    }

    private static void pom(final Path repository, final String artifactId, final String version,
            final String packaging, final String dependencies, final String more) throws IOException {
        final Path folder = folder(repository, artifactId, version);
        Files.writeString(folder.resolve(artifactId + "-" + version + ".pom"), """
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              <modelVersion>4.0.0</modelVersion>
              <groupId>%s</groupId>
              <artifactId>%s</artifactId>
              <version>%s</version>
              <packaging>%s</packaging>
              %s
              <dependencies>%s</dependencies>
            </project>
            """.formatted(GROUP, artifactId, version, packaging, more, dependencies), StandardCharsets.UTF_8);
    }

    private static void jar(final Path repository, final String artifactId, final String version)
            throws IOException {
        final Path folder = folder(repository, artifactId, version);
        try (OutputStream out = Files.newOutputStream(folder.resolve(artifactId + "-" + version + ".jar"));
                JarOutputStream jar = new JarOutputStream(out, new Manifest())) {
            jar.flush();
        }
    }

    private static Path folder(final Path repository, final String artifactId, final String version)
            throws IOException {
        return Files.createDirectories(repository.resolve(GROUP.replace('.', '/')).resolve(artifactId)
            .resolve(version));
    }
}
