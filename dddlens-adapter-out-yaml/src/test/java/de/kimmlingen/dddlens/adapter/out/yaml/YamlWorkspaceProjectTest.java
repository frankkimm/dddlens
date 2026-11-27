package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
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

@DisplayName("YamlWorkspaceAdapter: projects and repositories")
class YamlWorkspaceProjectTest {

    private static final String HASH = "500158f732419217507c7656904b8e6aa1bcc0d6";

    private final YamlWorkspaceAdapter adapter = new YamlWorkspaceAdapter();

    @TempDir
    private Path dir;

    @Test
    @DisplayName("reads a project directory and the choice of sources without artifacts")
    void shouldReadProjectDirectory() throws IOException {
        final Workspace workspace = adapter.load(write("""
            version: 1
            applications:
              - name: shop
                directory: ../projects/shop
                source: sources
            """));

        final Application shop = workspace.applications().getFirst();
        assertThat(shop.analysis()).isEmpty();
        assertThat(shop.project().directory()).isEqualTo(dir.getParent().resolve("projects/shop"));
        assertThat(shop.project().selection()).isEqualTo(SourceSelection.SOURCES);
        assertThat(workspace.checkouts()).isEqualTo(dir.resolve(".dddlens/repositories"));
    }

    @Test
    @DisplayName("reads a repository with a folder inside its copy and a folder for copies")
    void shouldReadRepository() throws IOException {
        final Workspace workspace = adapter.load(write("""
            version: 1
            checkouts: copies
            applications:
              - name: jpa
                repository:
                  url: https://github.com/acme/examples
                  commit: %s
                directory: jpa-example
              - name: tagged
                repository: { url: "git@github.com:acme/other.git", tag: v1.2 }
            """.formatted(HASH)));

        final Application jpa = workspace.applications().getFirst();
        assertThat(workspace.checkouts()).isEqualTo(dir.resolve("copies"));
        assertThat(jpa.project().repository().commit()).isEqualTo(HASH);
        assertThat(workspace.projectDirectory(jpa))
            .contains(dir.resolve("copies/github.com/acme/examples/jpa-example"));
        assertThat(jpa.project().selection()).isEqualTo(SourceSelection.AUTO);
        assertThat(workspace.applications().get(1).project().repository().requested()).isEqualTo("tags/v1.2");
    }

    @Test
    @DisplayName("rejects an unknown source, a branch as commit and an application without artifacts and project")
    void shouldRejectInvalidEntries() throws IOException {
        assertThatThrownBy(() -> adapter.load(write("""
            version: 1
            applications:
              - name: shop
                directory: shop
                source: jars
            """))).isInstanceOf(DddlensException.class).hasMessageContaining("DDDLENS-004")
            .hasMessageContaining("unknown source 'jars'").hasMessageContaining("applications[0]");
        assertThatThrownBy(() -> adapter.load(write("""
            version: 1
            applications:
              - name: shop
                repository: { url: "https://github.com/acme/shop", commit: main }
            """))).isInstanceOf(DddlensException.class).hasMessageContaining("full hash");
        assertThatThrownBy(() -> adapter.load(write("""
            version: 1
            applications:
              - name: shop
                source: sources
            """))).isInstanceOf(DddlensException.class).hasMessageContaining("under analysis");
        assertThatThrownBy(() -> adapter.load(write("""
            version: 1
            applications:
              - name: shop
                repository: { commit: %s }
            """.formatted(HASH)))).isInstanceOf(DddlensException.class).hasMessageContaining("url");
    }

    @Test
    @DisplayName("reads a fixed commit or tag of a project directory and rejects one without directory")
    void shouldReadFixedStates() throws IOException {
        final Workspace workspace = adapter.load(write("""
            version: 1
            applications:
              - name: shop
                directory: ../projects/shop
                commit: %s
              - name: billing
                directory: ../projects/billing
                tag: v2.1
              - name: plain
                directory: ../projects/plain
            """.formatted(HASH)));

        assertThat(workspace.applications()).extracting(application -> application.project().fixed())
            .extracting(fixed -> fixed == null ? null : fixed.commit() != null ? fixed.commit() : fixed.tag())
            .containsExactly(HASH, "v2.1", null);
        assertThatThrownBy(() -> adapter.load(write("""
            version: 1
            applications:
              - name: shop
                analysis: [com.example:shop:1.0]
                commit: %s
            """.formatted(HASH)))).isInstanceOf(DddlensException.class).hasMessageContaining("directory");
        assertThatThrownBy(() -> adapter.load(write("""
            version: 1
            applications:
              - name: shop
                repository: { url: "https://github.com/acme/shop", commit: %s }
                tag: v1
            """.formatted(HASH)))).isInstanceOf(DddlensException.class).hasMessageContaining("repository.tag");
    }

    private Path write(final String text) throws IOException {
        return Files.writeString(dir.resolve("dddlens-workspace.yaml"), text, StandardCharsets.UTF_8);
    }
}
