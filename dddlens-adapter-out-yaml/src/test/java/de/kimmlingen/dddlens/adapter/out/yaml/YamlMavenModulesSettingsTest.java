package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.ModuleLayer;
import de.kimmlingen.dddlens.domain.module.ModuleSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Settings of the Maven modules")
class YamlMavenModulesSettingsTest {

    private static final String HEADER = """
        version: 1
        basePackage: com.example
        scope:
          packages: [domain..]
        modules:
          shop-adapter-web: web
        """;

    private final YamlConfigurationAdapter configurations = new YamlConfigurationAdapter();

    @TempDir
    private Path dir;

    @Test
    @DisplayName("use the defaults without section and keep the abbreviations of the modules")
    void shouldUseTheDefaults() throws IOException {
        final var configuration = configurations.load(configuration(HEADER));

        assertThat(configuration.mavenModules()).isEqualTo(ModuleSettings.defaults());
        assertThat(configuration.modules()).containsEntry("shop-adapter-web", "web");
    }

    @Test
    @DisplayName("read all keys")
    void shouldReadAllKeys() throws IOException {
        final ModuleSettings settings = configurations.load(configuration(HEADER + """
            mavenModules:
              diagram: false
              check: false
              severity: Error
              layers:
                shop-boot: configuration
                shop-web: Inbound
              libraryGroups:
                com.example.messaging: messaging
                com.example.http: http-client
              domainAllowed:
                - com.fasterxml.jackson.core:jackson-annotations
            """)).mavenModules();

        assertThat(settings.diagram()).isFalse();
        assertThat(settings.check()).isFalse();
        assertThat(settings.severity()).isEqualTo(Severity.ERROR);
        assertThat(settings.layers()).isEqualTo(Map.of("shop-boot", ModuleLayer.CONFIGURATION, "shop-web",
            ModuleLayer.INBOUND_ADAPTER));
        assertThat(settings.libraryGroups()).isEqualTo(Map.of("com.example.messaging", LibraryGroup.MESSAGING,
            "com.example.http", LibraryGroup.HTTP_CLIENT));
        assertThat(settings.domainAllowed()).isEqualTo(List.of("com.fasterxml.jackson.core:jackson-annotations"));
    }

    @Test
    @DisplayName("reject unknown values with their position")
    void shouldRejectUnknownValues() throws IOException {
        final Path layer = configuration(HEADER + "mavenModules:\n  layers:\n    shop-boot: mixed\n");
        final Path group = configuration(HEADER + "mavenModules:\n  libraryGroups:\n    com.example: rest\n");
        final Path severity = configuration(HEADER + "mavenModules:\n  severity: fatal\n");
        final Path key = configuration(HEADER + "mavenModules:\n  colour: red\n");

        assertThatThrownBy(() -> configurations.load(layer)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("line 9").hasMessageContaining("unknown layer 'mixed'");
        assertThatThrownBy(() -> configurations.load(group)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("unknown library group 'rest'");
        assertThatThrownBy(() -> configurations.load(severity)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("unknown severity 'fatal'");
        assertThatThrownBy(() -> configurations.load(key)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("colour");
    }

    private Path configuration(final String text) throws IOException {
        final Path file = dir.resolve("dddlens-" + Math.abs(text.hashCode()) + ".yaml");
        Files.writeString(file, text, StandardCharsets.UTF_8);
        return file;
    }
}
