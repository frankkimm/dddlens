package de.kimmlingen.dddlens.domain.workspace;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.domain.workspace.ApplicationTest.ROOT;
import static de.kimmlingen.dddlens.domain.workspace.RepositorySourceTest.HASH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Fixed states of project directories and their copies")
class FixedStateTest {

    @Test
    @DisplayName("needs exactly one of commit and tag, a commit as full hash")
    void shouldCheckTheState() {
        assertThat(FixedState.ofCommit(HASH.toUpperCase()).commit()).isEqualTo(HASH);
        assertThat(new FixedState(null, " v1.0 ").tag()).isEqualTo("v1.0");
        assertThatThrownBy(() -> new FixedState(null, null)).hasMessageContaining("exactly one");
        assertThatThrownBy(() -> new FixedState(HASH, "v1.0")).hasMessageContaining("exactly one");
        assertThatThrownBy(() -> FixedState.ofCommit("main")).hasMessageContaining("full hash");
    }

    @Test
    @DisplayName("belongs to a project directory")
    void shouldNeedADirectory() {
        assertThatThrownBy(() -> new ProjectSource(null, null, null, SourceSelection.AUTO, List.of(),
            FixedState.ofCommit(HASH))).hasMessageContaining("project directory");
        assertThat(new ProjectSource(ROOT.resolve("shop"), null, null, SourceSelection.SOURCES, List.of("x"),
            FixedState.ofCommit(HASH)).fixed().commit()).isEqualTo(HASH);
    }

    @Test
    @DisplayName("keeps a copy of its own per state below states/, short enough for deep build folders")
    void shouldPlaceAStateCopy() {
        final RepositorySource state = RepositorySource.state(ROOT.resolve("projects/shop"), HASH, null);

        assertThat(state.perState()).isTrue();
        assertThat(state.checkoutPath().getNameCount()).isEqualTo(3);
        assertThat(state.checkoutPath().getName(0)).isEqualTo(Path.of("states"));
        assertThat(state.checkoutPath().getName(1).toString()).startsWith("shop-");
        assertThat(state.checkoutPath().getName(2)).isEqualTo(Path.of(HASH.substring(0, 12)));
        assertThat(RepositorySource.state(ROOT.resolve("projects/shop"), null, "v1.0").checkoutPath().getName(2))
            .isEqualTo(Path.of("tag-v1.0"));
        assertThat(new RepositorySource("https://github.com/acme/shop", HASH, null).checkoutPath())
            .isEqualTo(Path.of("github.com/acme/shop"));
    }

    @Test
    @DisplayName("moves project, configuration and build into the copy, keeps paths outside the repository")
    void shouldMoveTheApplicationIntoACopy() {
        final Path repository = ROOT.resolve("projects/shop");
        final Path copy = ROOT.resolve("copies/shop-1/abc");
        final Application application = new Application("shop", "1", List.of(), List.of(),
            repository.resolve("dddlens/dddlens.yaml"), new OutputLocation(ROOT.resolve("out/shop"), false),
            new Build(repository, "mvn package", Duration.ofMinutes(5)), false, null, null,
            new ProjectSource(repository, null, null, SourceSelection.CLASSES, List.of("tools"),
                FixedState.ofCommit(HASH)), null);

        final Application moved = application.inCopy(repository, copy, new OutputLocation(copy.resolve("out"), true));

        assertThat(moved.project().directory()).isEqualTo(copy);
        assertThat(moved.project().fixed()).isNull();
        assertThat(moved.project().excluded()).containsExactly("tools");
        assertThat(moved.project().selection()).isEqualTo(SourceSelection.CLASSES);
        assertThat(moved.configFile()).isEqualTo(copy.resolve("dddlens/dddlens.yaml"));
        assertThat(moved.build().directory()).isEqualTo(copy);
        assertThat(moved.build().command()).isEqualTo("mvn package");
        assertThat(moved.output().directory()).isEqualTo(copy.resolve("out"));
        final Application outside = new Application("shop", "1", List.of(), List.of(),
            ROOT.resolve("elsewhere/dddlens.yaml"), new OutputLocation(ROOT.resolve("out/shop"), false), null, false,
            null, null, new ProjectSource(repository, null, null, SourceSelection.AUTO), null);
        assertThat(outside.inCopy(repository, copy, outside.output()).configFile())
            .isEqualTo(ROOT.resolve("elsewhere/dddlens.yaml"));
    }
}
