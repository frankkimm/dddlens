package de.kimmlingen.dddlens.bootstrap;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("DddlensRequest")
class DddlensRequestTest {

    private static final Path CONFIG = Path.of("dddlens.yaml");

    private static final Path OUTPUT = Path.of("out");

    @Test
    @DisplayName("copies the lists, so that later changes of the caller have no effect")
    void shouldCopyLists() {
        final List<Path> analysis = new ArrayList<>(List.of(Path.of("classes")));
        final List<Path> classpath = new ArrayList<>(List.of(Path.of("lib.jar")));

        final DddlensRequest request = new DddlensRequest(CONFIG, analysis, classpath, OUTPUT, true);
        analysis.clear();
        classpath.clear();

        assertThat(request.analysisEntries()).containsExactly(Path.of("classes"));
        assertThat(request.classpath()).containsExactly(Path.of("lib.jar"));
        assertThat(request.strict()).isTrue();
    }

    @Test
    @DisplayName("treats a missing class path as empty")
    void shouldDefaultClasspath() {
        final DddlensRequest request = new DddlensRequest(CONFIG, List.of(), null, OUTPUT, false);

        assertThat(request.classpath()).isEmpty();
    }

    @Test
    @DisplayName("rejects a missing configuration, analysis input or output directory")
    void shouldRejectMissingComponents() {
        assertThatThrownBy(() -> new DddlensRequest(null, List.of(), List.of(), OUTPUT, false))
            .isInstanceOf(NullPointerException.class).hasMessageContaining("configFile");
        assertThatThrownBy(() -> new DddlensRequest(CONFIG, null, List.of(), OUTPUT, false))
            .isInstanceOf(NullPointerException.class).hasMessageContaining("analysisEntries");
        assertThatThrownBy(() -> new DddlensRequest(CONFIG, List.of(), List.of(), null, false))
            .isInstanceOf(NullPointerException.class).hasMessageContaining("outputDirectory");
    }
}
