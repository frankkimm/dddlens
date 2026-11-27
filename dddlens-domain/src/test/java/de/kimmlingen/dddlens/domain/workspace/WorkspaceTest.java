package de.kimmlingen.dddlens.domain.workspace;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.domain.workspace.ApplicationTest.ROOT;
import static de.kimmlingen.dddlens.domain.workspace.ApplicationTest.application;
import static de.kimmlingen.dddlens.domain.workspace.ApplicationTest.c;
import static de.kimmlingen.dddlens.domain.workspace.ApplicationTest.output;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Workspace")
class WorkspaceTest {

    private static final Path FILE = ROOT.resolve("dddlens-workspace.yaml");

    @Test
    @DisplayName("is valid with unique names and output directories")
    void shouldAcceptValidWorkspace() {
        final Workspace workspace = new Workspace(FILE, List.of(app("order"), app("billing")));

        assertThat(workspace.validate()).isEmpty();
        assertThat(workspace.directory()).isEqualTo(ROOT);
    }

    @Test
    @DisplayName("reports names and output directories used more than once")
    void shouldReportDuplicates() {
        final Application other = new Application("billing", "1", List.of(c("g:b")), null,
            ROOT.resolve("billing/dddlens.yaml"), output("order", true), null, false);

        final List<WorkspaceViolation> violations = new Workspace(FILE,
            List.of(app("order"), app("order"), other)).validate();

        assertThat(violations).extracting(WorkspaceViolation::toString).containsExactly(
            "order: the name is used more than once",
            "order: output directory " + ROOT.resolve("order") + " is also used by order",
            "billing: output directory " + ROOT.resolve("order") + " is also used by order");
    }

    @Test
    @DisplayName("rejects a default output directory inside a project directory but accepts an explicit one")
    void shouldProtectProjectDirectories() {
        final Build build = new Build(ROOT, "mvn install", null);
        final Application built = new Application("order", "1", List.of(c("g:a")), null,
            ROOT.resolve("order/dddlens.yaml"), output("docs-order", true), build, false);

        assertThat(new Workspace(FILE, List.of(built, app("billing"))).validate())
            .extracting(WorkspaceViolation::application).containsExactly("billing");
        assertThat(new Workspace(FILE, List.of(built)).validate()).isEmpty();
    }

    @Test
    @DisplayName("selects applications by name in the order of the file")
    void shouldSelectApplications() {
        final Workspace workspace = new Workspace(FILE, List.of(app("order"), app("billing"), app("shipping")));

        assertThat(workspace.select(Set.of("shipping", "order")).applications()).extracting(Application::name)
            .containsExactly("order", "shipping");
        assertThat(workspace.select(Set.of())).isSameAs(workspace);
        assertThat(workspace.select(null)).isSameAs(workspace);
        assertThatThrownBy(() -> workspace.select(Set.of("order", "invoice")))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("invoice")
            .hasMessageContaining("known: order, billing, shipping");
    }

    @Test
    @DisplayName("requires an absolute file and at least one application")
    void shouldValidateComponents() {
        assertThatThrownBy(() -> new Workspace(Path.of("ws.yaml"), List.of(app("order"))))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Workspace(FILE, List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new WorkspaceViolation("order", " ")).isInstanceOf(IllegalArgumentException.class);
        assertThat(new WorkspaceViolation(null, "broken")).hasToString("broken");
    }

    @Test
    @DisplayName("names its own folder first and the output folder of every application as folders a run writes to")
    void shouldNameTheOutputFolders() {
        final Workspace workspace = new Workspace(FILE, List.of(app("order"), app("billing")));

        final List<Path> folders = workspace.outputFolders();

        assertThat(folders.getFirst()).isEqualTo(ROOT.toAbsolutePath().normalize());
        assertThat(folders).doesNotHaveDuplicates().allMatch(Path::isAbsolute)
            .contains(workspace.application("order").output().directory().toAbsolutePath().normalize(),
                workspace.application("billing").output().directory().toAbsolutePath().normalize());
    }

    private static Application app(final String name) {
        return application(name, "1", List.of(c("g:" + name)), null);
    }
}
