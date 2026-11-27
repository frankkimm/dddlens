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
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("AnalyzeMojo")
class AnalyzeMojoTest {

    private static final String BASE = "de.kimmlingen.dddlens.adapter.in.maven";

    @TempDir
    private Path directory;

    @Test
    @DisplayName("writes the configuration, report and export of a project without configuration")
    void shouldWriteConfiguration() throws Exception {
        final AnalyzeMojo mojo = mojo(null);

        mojo.execute();

        assertThat(directory.resolve("dddlens.yaml")).exists();
        assertThat(directory.resolve("out/analysis/analysis-report.md")).exists();
        assertThat(directory.resolve("out/analysis/analysis.json")).exists();
    }

    @Test
    @DisplayName("keeps an existing configuration and writes the proposal next to the report")
    void shouldKeepExistingConfiguration() throws Exception {
        Files.writeString(directory.resolve("dddlens.yaml"), "version: 1\nbasePackage: " + BASE
            + "\nscope:\n  packages: [fixture..]\n");
        final AnalyzeMojo mojo = mojo(null);

        mojo.execute();

        assertThat(directory.resolve("dddlens.yaml")).content().startsWith("version: 1");
        assertThat(directory.resolve("out/analysis/dddlens.proposed.yaml")).exists();
    }

    @Test
    @DisplayName("fails on a partial proposal only with failOnPartial")
    void shouldFailOnPartialOnlyWhenAsked() throws Exception {
        final AnalyzeMojo tolerant = mojo(null);
        final AnalyzeMojo strict = mojo(null);
        set(strict, "failOnPartial", true);

        tolerant.execute();
        Files.delete(directory.resolve("dddlens.yaml"));

        assertThatThrownBy(strict::execute).isInstanceOf(MojoFailureException.class)
            .hasMessageContaining("partial proposal");
    }

    @Test
    @DisplayName("rejects an unknown profile")
    void shouldRejectUnknownProfile() throws Exception {
        final AnalyzeMojo mojo = mojo("onion");

        assertThatThrownBy(mojo::execute).isInstanceOf(MojoExecutionException.class)
            .hasMessageContaining("hexagonal");
    }

    private AnalyzeMojo mojo(final String profile) throws IOException, ReflectiveOperationException,
            URISyntaxException {
        final MavenProject project = new MavenProject();
        project.getBuild().setOutputDirectory(directory.resolve("missing-classes").toString());
        project.setArtifacts(Set.of());
        final AnalyzeMojo mojo = new AnalyzeMojo();
        set(mojo, "project", project);
        set(mojo, "configFile", directory.resolve("dddlens.yaml").toFile());
        set(mojo, "classesDirectories", List.<File>of(fixtureClasses().toFile()));
        set(mojo, "outputDirectory", directory.resolve("out").toFile());
        set(mojo, "profile", profile);
        set(mojo, "basePackage", BASE);
        set(mojo, "language", "en");
        return mojo;
    }

    private static Path fixtureClasses() throws URISyntaxException {
        return Path.of(FixtureOrder.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    }

    private static void set(final Object target, final String name, final Object value)
            throws ReflectiveOperationException {
        final Field field = AnalyzeMojo.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
