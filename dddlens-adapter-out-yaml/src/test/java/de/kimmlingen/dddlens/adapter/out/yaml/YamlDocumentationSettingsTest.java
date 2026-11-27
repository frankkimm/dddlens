package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.documentation.DocumentationFormat;
import de.kimmlingen.dddlens.domain.documentation.DocumentationSettings;
import de.kimmlingen.dddlens.domain.documentation.EmbedMode;
import de.kimmlingen.dddlens.domain.documentation.SectionId;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Settings of the documentation pages")
class YamlDocumentationSettingsTest {

    private static final String HEADER = """
        version: 1
        basePackage: com.example
        scope:
          packages: [domain..]
        """;

    private static final String APPLICATIONS = """
        applications:
          - name: order
            analysis: com.example:order:1.0
        """;

    private final YamlConfigurationAdapter configurations = new YamlConfigurationAdapter();

    private final YamlWorkspaceAdapter workspaces = new YamlWorkspaceAdapter();

    @TempDir
    private Path dir;

    @Test
    @DisplayName("are off by default in a configuration and a workspace file")
    void shouldBeOffByDefault() throws IOException {
        assertThat(configurations.load(configuration(HEADER)).output().documentation())
            .isEqualTo(DocumentationSettings.off());
        assertThat(configurations.load(configuration(HEADER + "output:\n  language: de\n")).output().documentation()
            .enabled()).isFalse();
        assertThat(workspaces.load(workspace("version: 1\n" + APPLICATIONS)).documentation().enabled()).isFalse();
    }

    @Test
    @DisplayName("reads all keys of a configuration")
    void shouldReadAConfiguration() throws IOException {
        final DocumentationSettings settings = configurations.load(configuration(HEADER + """
            output:
              documentation:
                enabled: true
                format: asciidoc
                directory: pages
                language: de
                headingLevel: 2
                sections: [domain, use-cases, findings]
                embed: link
            """)).output().documentation();

        assertThat(settings.enabled()).isTrue();
        assertThat(settings.format()).isEqualTo(DocumentationFormat.ASCIIDOC);
        assertThat(settings.directory()).isEqualTo(Path.of("pages"));
        assertThat(settings.language()).isEqualTo("de");
        assertThat(settings.headingLevel()).isEqualTo(2);
        assertThat(settings.sections()).containsExactly(SectionId.DOMAIN, SectionId.USE_CASES, SectionId.FINDINGS,
            SectionId.SYSTEM_FINDINGS);
        assertThat(settings.embed()).isEqualTo(EmbedMode.LINK);
    }

    @Test
    @DisplayName("reads a workspace file with the target folder next to it")
    void shouldReadAWorkspaceFile() throws IOException {
        final Workspace workspace = workspaces.load(workspace("""
            version: 1
            documentation:
              enabled: true
              directory: docs/generated
              indexName: start
            """ + APPLICATIONS));

        assertThat(workspace.documentation().enabled()).isTrue();
        assertThat(workspace.documentation().directory()).isEqualTo(dir.resolve("docs/generated"));
        assertThat(workspace.documentation().indexName()).isEqualTo("start");
        assertThat(workspace.documentation().format()).isEqualTo(DocumentationFormat.MARKDOWN);
    }

    @Test
    @DisplayName("rejects unknown values and keys with their position")
    void shouldRejectInvalidValues() throws IOException {
        assertInvalid("    format: html\n", "line 8, column 13 (output.documentation.format): unknown value 'html'; "
            + "known: markdown, asciidoc");
        assertInvalid("    embed: mermaid\n", "(output.documentation.embed): unknown value 'mermaid'; known: auto, "
            + "svg, link");
        assertInvalid("    language: fr\n", "(output.documentation.language): unknown language 'fr'; known: en, de");
        assertInvalid("    headingLevel: 5\n", "(output.documentation.headingLevel): the level is 1 to 4, not 5");
        assertInvalid("    sections: [domain, glossary]\n", "unknown section 'glossary'; known: overview, parts");
        assertInvalid("    indexName: start\n", "only a workspace file has an overview page");
        assertInvalid("    colour: red\n", "colour");

        final Path wrongLevel = workspace("version: 1\ndocumentation:\n  headingLevel: 0\n" + APPLICATIONS);
        assertThatThrownBy(() -> workspaces.load(wrongLevel)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("dddlens-workspace.yaml at line 3, column 17 (documentation.headingLevel)");
    }

    private void assertInvalid(final String keys, final String message) throws IOException {
        final Path file = configuration(HEADER + "output:\n  documentation:\n    enabled: true\n" + keys);

        assertThatThrownBy(() -> configurations.load(file)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-001").hasMessageContaining(message);
    }

    private Path configuration(final String content) throws IOException {
        return Files.writeString(dir.resolve("dddlens.yaml"), content, StandardCharsets.UTF_8);
    }

    private Path workspace(final String content) throws IOException {
        return Files.writeString(dir.resolve("dddlens-workspace.yaml"), content, StandardCharsets.UTF_8);
    }
}
