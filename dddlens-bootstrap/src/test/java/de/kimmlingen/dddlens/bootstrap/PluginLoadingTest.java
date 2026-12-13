package de.kimmlingen.dddlens.bootstrap;

import de.kimmlingen.dddlens.adapter.out.plugins.ExtensionRegistry;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionOrigin;
import de.kimmlingen.dddlens.application.rolemodel.model.PluginSettings;
import de.kimmlingen.dddlens.application.workspace.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarOutputStream;
import java.util.zip.ZipEntry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Loading of extensions on demand")
class PluginLoadingTest {

    @TempDir
    private Path dir;

    private final List<List<ArtifactCoordinate>> asked = new ArrayList<>();

    @Test
    @DisplayName("resolves nothing if the workspace needs no module")
    void shouldResolveNothingWithoutDemand() {
        PluginLoading.registry(PluginSettings.NONE, resolution(List.of()), getClass().getClassLoader(), "1.2.3");

        assertThat(asked).isEmpty();
    }

    @Test
    @DisplayName("resolves a needed module in the version of dddlens and then the artifact of the platform")
    void shouldResolveModuleAndPlatform() throws IOException {
        final Path module = jar("module.jar", PluginLoading.PLATFORM_ARTIFACTS,
            PluginLoading.platform() + "=com.example:native-lib:9\n");
        final Path natives = jar("native.jar", "native.txt", "x");

        PluginLoading.registry(PluginSettings.NONE.demanding("dddlens-deployment"),
            resolution(List.of(module, natives)), getClass().getClassLoader(), "1.2.3");

        assertThat(asked).hasSize(2);
        assertThat(asked.getFirst()).extracting(ArtifactCoordinate::toString)
            .containsExactly("de.kimmlingen.dddlens:dddlens-deployment:1.2.3");
        assertThat(asked.get(1)).extracting(ArtifactCoordinate::toString).containsExactly("com.example:native-lib:9");
    }

    @Test
    @DisplayName("does not load a module that is on the class path already")
    void shouldSkipModuleOnClassPath() throws IOException {
        final Path marker = jar("marker.jar", PluginLoading.MODULE_MARKER + "dddlens-deployment.properties", "");
        try (URLClassLoader parent = new URLClassLoader(new URL[] {marker.toUri().toURL()},
            getClass().getClassLoader())) {
            PluginLoading.registry(PluginSettings.NONE.demanding("dddlens-deployment"), resolution(List.of()), parent,
                "1.2.3");
        }

        assertThat(asked).isEmpty();
    }

    @Test
    @DisplayName("goes on without a needed module that cannot be resolved and names it with the local Maven repository")
    void shouldExplainMissingModule() {
        final ArtifactResolutionPort offline = (analysis, classpath, repository) -> {
            throw new DddlensException(DddlensException.INVALID_INPUT, "offline");
        };

        final ExtensionRegistry registry = PluginLoading.registry(PluginSettings.NONE.demanding(
            "dddlens-deployment"), offline, getClass().getClassLoader(), "1.2.3");

        assertThat(registry.unavailable()).containsOnlyKeys("de.kimmlingen.dddlens:dddlens-deployment:1.2.3");
        assertThat(registry.unavailable("dddlens-deployment")).contains("de.kimmlingen.dddlens:dddlens-deployment:1.2.3",
            "local Maven repository", "offline");
        assertThat(registry.unavailable("dddlens-process")).isEmpty();
    }

    @Test
    @DisplayName("still fails for an extension the user named that cannot be resolved")
    void shouldFailForMissingPluginOfTheUser() {
        final ArtifactResolutionPort offline = (analysis, classpath, repository) -> {
            throw new DddlensException(DddlensException.INVALID_INPUT, "offline");
        };
        final PluginSettings named = new PluginSettings(List.of(new PluginSettings.Plugin("com.example:rules:1.0",
            null, ExtensionOrigin.WORKSPACE)), java.util.Set.of());

        assertThatThrownBy(() -> PluginLoading.registry(named, offline, getClass().getClassLoader(), "1.2.3"))
            .isInstanceOf(DddlensException.class).hasMessageContaining("offline");
    }

    @Test
    @DisplayName("names the platform as system and processor")
    void shouldNamePlatform() {
        assertThat(PluginLoading.platform()).matches("(windows|linux|darwin)-(amd64|arm64)");
    }

    /** Answers the first request with the first jar, the second with the second. */
    private ArtifactResolutionPort resolution(final List<Path> jars) {
        return (analysis, classpath, repository) -> {
            asked.add(analysis);
            return new AnalysisInput(List.of(jars.get(asked.size() - 1)), List.of());
        };
    }

    private Path jar(final String name, final String entry, final String content) throws IOException {
        final Path jar = dir.resolve(name);
        try (OutputStream out = Files.newOutputStream(jar); JarOutputStream zip = new JarOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(content.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return jar;
    }
}
