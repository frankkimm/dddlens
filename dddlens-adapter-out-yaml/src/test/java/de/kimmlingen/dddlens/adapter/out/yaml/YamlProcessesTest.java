package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.ProcessesConfig;
import de.kimmlingen.dddlens.domain.workspace.ProcessSource;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Processes in workspace and configuration")
class YamlProcessesTest {

    private static final String BASE = """
        version: 1
        basePackage: com.example.flow
        scope:
          packages: [domain..]
        """;

    @TempDir
    private Path dir;

    private Path write(final String name, final String content) throws IOException {
        final Path file = dir.resolve(name);
        Files.writeString(file, content);
        return file;
    }

    @Test
    @DisplayName("reads the further sources of process models of an application")
    void shouldReadProcessSources() throws IOException {
        final Workspace workspace = new YamlWorkspaceAdapter().load(write("workspace.yaml", """
            version: 1
            applications:
              - name: flows
                directory: ../flows
                processes:
                  - ../order-models
                  - repository: { url: "https://git.example.org/order-models", tag: v1 }
                    directory: models
                  - artifact: com.example:order-models:1.2.0
            """));

        assertThat(workspace.contracts("flows").processes()).extracting(ProcessSource::kind).containsExactly(
            ProcessSource.Kind.FILE, ProcessSource.Kind.REPOSITORY, ProcessSource.Kind.ARTIFACT);
        assertThat(workspace.contracts("flows").processes()).extracting(ProcessSource::label)
            .containsExactly("order-models", "order-models/models", "com.example:order-models:1.2.0");
        assertThat(workspace.contracts("flows").processes().getFirst().path())
            .isEqualTo(dir.resolve("../order-models").normalize());
    }

    @Test
    @DisplayName("rejects an entry of processes of another form")
    void shouldRejectWrongProcessSource() throws IOException {
        final Path file = write("workspace.yaml", """
            version: 1
            applications:
              - name: flows
                directory: ../flows
                processes:
                  - url: https://example.org/models
            """);

        assertThatThrownBy(() -> new YamlWorkspaceAdapter().load(file)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("an entry of processes");
    }

    @Test
    @DisplayName("reads the section processes of the configuration")
    void shouldReadProcessesSection() throws IOException {
        final ProcessesConfig processes = new YamlConfigurationAdapter().load(write("dddlens.yaml", BASE + """
            processes:
              workers:
                - implementing: com.example.flow.TaskHandler
                  key: name
                  workType: "flows.handlers.{key}.type"
                - workType: "flows.shortcuts.*.type"
                  registeredBy: com.example.flow.HandlerSetup
                  kind: companion
              deployments:
                - configuration: "flows.models.*.file"
                - configuration: "flows.models.*.id"
                  kind: processId
              messages:
                - message: DocumentReceived
                  channel: documents
            """)).processes();

        assertThat(processes.enabled()).isTrue();
        assertThat(processes.workers()).extracting(ProcessesConfig.WorkerPattern::kind).containsExactly(
            ProcessesConfig.WorkerPattern.Kind.STEP, ProcessesConfig.WorkerPattern.Kind.COMPANION);
        assertThat(processes.deployments()).extracting(ProcessesConfig.DeploymentPattern::processId)
            .containsExactly(false, true);
        assertThat(processes.messages()).singleElement().satisfies(message ->
            assertThat(message.channel()).isEqualTo("documents"));
    }

    @Test
    @DisplayName("without the section models are read; enabled false switches them off")
    void shouldDefaultAndSwitchOff() throws IOException {
        assertThat(new YamlConfigurationAdapter().load(write("dddlens.yaml", BASE)).processes())
            .isEqualTo(ProcessesConfig.DEFAULTS);
        assertThat(new YamlConfigurationAdapter().load(write("dddlens.yaml", BASE + "processes:\n  enabled: false\n"))
            .processes().enabled()).isFalse();
    }

    @Test
    @DisplayName("rejects patterns that do not hold")
    void shouldRejectInvalidPatterns() throws IOException {
        final Path missingKey = write("dddlens.yaml", BASE + """
            processes:
              workers:
                - implementing: com.example.flow.TaskHandler
                  workType: "flows.handlers.type"
            """);
        assertThatThrownBy(() -> new YamlConfigurationAdapter().load(missingKey))
            .isInstanceOf(DddlensException.class).hasMessageContaining("needs key with implementing")
            .hasMessageContaining("{key} exactly once");
        final Path wrongKind = write("dddlens.yaml", BASE + """
            processes:
              workers:
                - workType: "a.*"
                  registeredBy: com.example.Setup
                  kind: other
              deployments:
                - configuration: x
                  kind: other
            """);
        assertThatThrownBy(() -> new YamlConfigurationAdapter().load(wrongKind))
            .isInstanceOf(DddlensException.class).hasMessageContaining("unknown kind other");
        final Path message = write("dddlens.yaml", BASE + """
            processes:
              workers:
                - workType: "a.*"
              messages:
                - message: m
            """);
        assertThatThrownBy(() -> new YamlConfigurationAdapter().load(message))
            .isInstanceOf(DddlensException.class).hasMessageContaining("needs registeredBy")
            .hasMessageContaining("either channel or contract");
    }
}
