package de.kimmlingen.dddlens.domain.workspace;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.domain.workspace.ApplicationTest.ROOT;
import static de.kimmlingen.dddlens.domain.workspace.ApplicationTest.c;
import static de.kimmlingen.dddlens.domain.workspace.ApplicationTest.output;
import static de.kimmlingen.dddlens.domain.workspace.RepositorySourceTest.HASH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Project of an application")
class ProjectSourceTest {

    private static final Path CHECKOUTS = ROOT.resolve(".dddlens/repositories");

    private static final RepositorySource REPOSITORY =
        new RepositorySource("https://github.com/acme/shop", HASH, null);

    @Test
    @DisplayName("finds the selection by its name in files and on the command line")
    void shouldParseSelection() {
        assertThat(SourceSelection.ofFileName(" Sources ")).contains(SourceSelection.SOURCES);
        assertThat(SourceSelection.ofFileName("auto")).contains(SourceSelection.AUTO);
        assertThat(SourceSelection.ofFileName("jar")).isEmpty();
        assertThat(SourceSelection.ofFileName(null)).isEmpty();
        assertThat(SourceSelection.CLASSES.fileName()).isEqualTo("classes");
    }

    @Test
    @DisplayName("has no project and chooses automatically by default")
    void shouldDefaultToNone() {
        assertThat(ProjectSource.NONE.hasProject()).isFalse();
        assertThat(ProjectSource.NONE.projectDirectory(CHECKOUTS)).isEmpty();
        assertThat(new ProjectSource(null, null, null, null).selection()).isEqualTo(SourceSelection.AUTO);
    }

    @Test
    @DisplayName("uses a named directory or the copy of the repository with its subfolder")
    void shouldResolveProjectDirectory() {
        assertThat(new ProjectSource(ROOT.resolve("shop/../shop2"), null, null, null).projectDirectory(CHECKOUTS))
            .contains(ROOT.resolve("shop2"));
        assertThat(new ProjectSource(null, REPOSITORY, null, null).projectDirectory(CHECKOUTS))
            .contains(CHECKOUTS.resolve("github.com/acme/shop"));
        assertThat(new ProjectSource(null, REPOSITORY, Path.of("module/./jpa"), null).projectDirectory(CHECKOUTS))
            .contains(CHECKOUTS.resolve("github.com/acme/shop/module/jpa"));
        assertThat(new ProjectSource(null, REPOSITORY, Path.of("."), null).subdirectory()).isNull();
    }

    @Test
    @DisplayName("rejects a directory together with a repository, relative directories and subfolders leaving the copy")
    void shouldRejectInvalidCombinations() {
        assertThatThrownBy(() -> new ProjectSource(ROOT.resolve("shop"), REPOSITORY, null, null))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("either");
        assertThatThrownBy(() -> new ProjectSource(Path.of("shop"), null, null, null))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("absolute");
        assertThatThrownBy(() -> new ProjectSource(null, REPOSITORY, Path.of("../other"), null))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("inside the copy");
        assertThatThrownBy(() -> new ProjectSource(null, null, Path.of("jpa"), null))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("needs a repository");
    }

    @Test
    @DisplayName("lets an application with a project name no artifacts and artifacts without version")
    void shouldAllowApplicationWithoutArtifacts() {
        final Application all = application(List.of(), new ProjectSource(null, REPOSITORY, null, null), null);
        final Application some = application(List.of(c("g:shop-domain")),
            new ProjectSource(ROOT.resolve("shop"), null, null, SourceSelection.SOURCES), null);

        assertThat(all.analysis()).isEmpty();
        assertThat(all.projectDirectory(CHECKOUTS)).contains(CHECKOUTS.resolve("github.com/acme/shop"));
        assertThat(some.analysis()).extracting(ArtifactCoordinate::key).containsExactly("g:shop-domain");
        assertThat(some.project().selection()).isEqualTo(SourceSelection.SOURCES);
    }

    @Test
    @DisplayName("takes the build directory as project when sources are requested or no artifact is named")
    void shouldFallBackToBuildDirectory() {
        final Build build = new Build(ROOT.resolve("shop"), "mvn install", Duration.ofMinutes(5));

        assertThat(application(List.of(), new ProjectSource(null, null, null, null), build)
            .projectDirectory(CHECKOUTS)).contains(ROOT.resolve("shop"));
        assertThat(application(List.of(c("g:a:1")), new ProjectSource(null, null, null, SourceSelection.SOURCES),
            build).projectDirectory(CHECKOUTS)).contains(ROOT.resolve("shop"));
        assertThat(application(List.of(c("g:a:1")), null, build).projectDirectory(CHECKOUTS)).isEmpty();
    }

    @Test
    @DisplayName("needs a project or a build for sources")
    void shouldRequireProjectForSources() {
        assertThatThrownBy(() -> application(List.of(c("g:a:1")),
            new ProjectSource(null, null, null, SourceSelection.SOURCES), null))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("source sources");
        assertThatThrownBy(() -> application(List.of(), null, null))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("at least one artifact");
    }

    @Test
    @DisplayName("keeps fetched copies next to the workspace file unless another folder is named")
    void shouldPlaceCheckouts() {
        final Path file = ROOT.resolve("ws/dddlens-workspace.yaml");
        final Application application = application(List.of(), new ProjectSource(null, REPOSITORY, null, null),
            null);

        assertThat(new Workspace(file, List.of(application)).checkouts())
            .isEqualTo(ROOT.resolve("ws/.dddlens/repositories"));
        final Workspace named = new Workspace(file, List.of(application), null, null, null, Path.of("../copies"));
        assertThat(named.checkouts()).isEqualTo(ROOT.resolve("copies"));
        assertThat(named.projectDirectory(application)).contains(ROOT.resolve("copies/github.com/acme/shop"));
        assertThat(named.select(java.util.Set.of("shop")).checkouts()).isEqualTo(named.checkouts());
    }

    @Test
    @DisplayName("rejects a default output directory inside the project directory of an application")
    void shouldRejectOutputInsideProject() {
        final Path file = ROOT.resolve("dddlens-workspace.yaml");
        final Application inside = new Application("shop", null, List.of(), null, ROOT.resolve("shop/dddlens.yaml"),
            new OutputLocation(ROOT.resolve("shop/out"), false), null, false, null, null,
            new ProjectSource(ROOT.resolve("shop"), null, null, null));

        assertThat(new Workspace(file, List.of(inside)).validate())
            .anySatisfy(violation -> assertThat(violation.toString()).contains("project directory of shop"));
    }

    @Test
    @DisplayName("looks for sources first in the copy of a fixed state, then in the project directory")
    void shouldLookForSourcesInTheCopyOfAFixedState() {
        final Path shop = ROOT.resolve("shop");
        final ProjectSource fixed = new ProjectSource(shop, null, null, null, List.of(), new FixedState(HASH, null));
        final Path copy = CHECKOUTS.resolve(RepositorySource.state(shop, HASH, null).checkoutPath());

        assertThat(fixed.fixedCopy(CHECKOUTS)).contains(copy);
        assertThat(fixed.fixedCopy(null)).isEmpty();
        assertThat(new ProjectSource(shop, null, null, null).fixedCopy(CHECKOUTS)).isEmpty();
        assertThat(new ProjectSource(null, REPOSITORY, null, null).fixedCopy(CHECKOUTS)).isEmpty();

        final Workspace workspace = new Workspace(ROOT.resolve("dddlens-workspace.yaml"),
            List.of(application(List.of(c("g:a:1")), fixed, null)));
        assertThat(workspace.sourceDirectories(workspace.applications().get(0))).containsExactly(copy, shop);
        final Workspace plain = new Workspace(ROOT.resolve("dddlens-workspace.yaml"),
            List.of(application(List.of(c("g:a:1")), new ProjectSource(shop, null, null, null), null)));
        assertThat(plain.sourceDirectories(plain.applications().get(0))).containsExactly(shop);
        final Workspace none = new Workspace(ROOT.resolve("dddlens-workspace.yaml"),
            List.of(application(List.of(c("g:a:1")), ProjectSource.NONE, null)));
        assertThat(none.sourceDirectories(none.applications().get(0))).isEmpty();
    }

    private static Application application(final List<ArtifactCoordinate> analysis, final ProjectSource project,
            final Build build) {
        return new Application("shop", null, analysis, null, ROOT.resolve("shop/dddlens.yaml"),
            output("shop-out", false), build, false, null, null, project);
    }
}
