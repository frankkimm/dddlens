package de.kimmlingen.dddlens.adapter.in.maven;

import de.kimmlingen.dddlens.adapter.in.maven.fixture.FixtureOrder;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.apache.maven.artifact.Artifact;
import org.apache.maven.artifact.DefaultArtifact;
import org.apache.maven.artifact.handler.DefaultArtifactHandler;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("DiagramMojo")
class DiagramMojoTest {

    private static final String VALUES = """
        version: 1
        basePackage: de.kimmlingen.dddlens.adapter.in.maven
        scope:
          packages: [fixture..]
        rules:
          - { package: fixture, role: VALUE_OBJECT }
        # without svg: outside of a Maven build there is no repository system to load the renderers from
        output:
          formats: [nomnoml, plantuml, html]
        """;

    private static final String AGGREGATE_WITHOUT_IDENTITY = VALUES + """
        classes:
          - { class: fixture.FixtureOrder, role: AGGREGATE_ROOT }
        """;

    @TempDir
    private Path directory;

    @Test
    @DisplayName("renders the classes of the configured directories into the output directory")
    void shouldRenderDiagrams() throws Exception {
        final DiagramMojo mojo = mojo(VALUES, List.of(fixtureClasses().toFile()), null, Set.of());

        mojo.execute();

        assertThat(directory.resolve("out/domain/overview.nomnoml")).exists();
        assertThat(directory.resolve("out/report.md")).exists();
    }

    @Test
    @DisplayName("fails on error findings unless failOnError is switched off")
    void shouldFailOnErrorFindings() throws Exception {
        final DiagramMojo failing = mojo(AGGREGATE_WITHOUT_IDENTITY, List.of(fixtureClasses().toFile()), null,
            Set.of());
        final DiagramMojo tolerant = mojo(AGGREGATE_WITHOUT_IDENTITY, List.of(fixtureClasses().toFile()), null,
            Set.of());
        set(tolerant, "failOnError", false);

        assertThatThrownBy(failing::execute).isInstanceOf(MojoFailureException.class).hasMessageContaining("error");
        tolerant.execute();
        assertThat(directory.resolve("out/report.md")).exists();
    }

    @Test
    @DisplayName("analyses the default output directory and named dependencies, rejects unknown ones")
    void shouldAnalyseArtifacts() throws Exception {
        final Artifact fixtures = artifact("com.example", "fixtures", fixtureClasses().toFile());
        final DiagramMojo withArtifact = mojo(VALUES, null, List.of("com.example:fixtures"), Set.of(fixtures));
        final DiagramMojo unknown = mojo(VALUES, null, List.of("com.example:missing"), Set.of(fixtures));

        withArtifact.execute();

        assertThat(directory.resolve("out/domain/overview.nomnoml")).exists();
        assertThatThrownBy(unknown::execute).isInstanceOf(MojoExecutionException.class)
            .hasMessageContaining("com.example:missing");
    }

    @Test
    @DisplayName("reports an invalid configuration and does nothing when skipped")
    void shouldReportInvalidConfigurationAndSkip() throws Exception {
        final DiagramMojo invalid = mojo("version: 2\n", List.of(fixtureClasses().toFile()), null, Set.of());
        final DiagramMojo skipped = mojo("version: 2\n", List.of(fixtureClasses().toFile()), null, Set.of());
        set(skipped, "skip", true);

        assertThatThrownBy(invalid::execute).isInstanceOf(MojoExecutionException.class);
        skipped.execute();
        assertThat(directory.resolve("out")).doesNotExist();
    }

    private DiagramMojo mojo(final String configuration, final List<File> classes, final List<String> artifacts,
            final Set<Artifact> dependencies) throws IOException, ReflectiveOperationException {
        final Path config = directory.resolve("dddlens.yaml");
        Files.writeString(config, configuration);
        final MavenProject project = new MavenProject();
        project.getBuild().setOutputDirectory(directory.resolve("missing-classes").toString());
        project.setArtifacts(dependencies);
        final DiagramMojo mojo = new DiagramMojo();
        set(mojo, "project", project);
        set(mojo, "configFile", config.toFile());
        set(mojo, "classesDirectories", classes);
        set(mojo, "artifacts", artifacts);
        set(mojo, "outputDirectory", directory.resolve("out").toFile());
        set(mojo, "failOnError", true);
        return mojo;
    }

    private static Artifact artifact(final String groupId, final String artifactId, final File file) {
        final Artifact artifact = new DefaultArtifact(groupId, artifactId, "1.0", "compile", "jar", null,
            new DefaultArtifactHandler("jar"));
        artifact.setFile(file);
        return artifact;
    }

    private static Path fixtureClasses() throws URISyntaxException {
        return Path.of(FixtureOrder.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    }

    private static void set(final Object target, final String name, final Object value)
            throws ReflectiveOperationException {
        final Field field = DiagramMojo.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
