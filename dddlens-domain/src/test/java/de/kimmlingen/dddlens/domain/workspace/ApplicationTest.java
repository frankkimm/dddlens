package de.kimmlingen.dddlens.domain.workspace;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Application")
class ApplicationTest {

    static final Path ROOT = Path.of("").toAbsolutePath().getRoot().resolve("docs");

    @Test
    @DisplayName("fills in the version of the application and keeps own versions")
    void shouldResolveVersions() {
        final Application application = application("order", "1.4.0", List.of(c("g:domain"), c("g:app:1.3.9")),
            List.of(c("g:adapter")));

        assertThat(application.resolvedAnalysis()).extracting(ArtifactCoordinate::toString)
            .containsExactly("g:domain:1.4.0", "g:app:1.3.9");
        assertThat(application.resolvedClasspath()).extracting(ArtifactCoordinate::toString)
            .containsExactly("g:adapter:1.4.0");
    }

    @Test
    @DisplayName("removes analysed artifacts and duplicates from the class path")
    void shouldRemoveDuplicates() {
        final Application application = application("order", "1", List.of(c("g:domain"), c("g:domain:1")),
            List.of(c("g:domain"), c("g:adapter"), c("g:adapter:2")));

        assertThat(application.analysis()).extracting(ArtifactCoordinate::key).containsExactly("g:domain");
        assertThat(application.classpath()).extracting(ArtifactCoordinate::toString).containsExactly("g:adapter");
    }

    @Test
    @DisplayName("rejects an artifact without version when the application has none")
    void shouldRejectMissingVersion() {
        assertThatThrownBy(() -> application("order", " ", List.of(c("g:domain:1")), List.of(c("g:adapter"))))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("g:adapter").hasMessageContaining(
                "no version");
        assertThat(application("order", null, List.of(c("g:domain:1")), null).classpath()).isEmpty();
    }

    @Test
    @DisplayName("needs at least one artifact to analyse")
    void shouldRequireAnalysedArtifact() {
        assertThatThrownBy(() -> application("order", "1", List.of(), null))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("at least one artifact");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ".", "..", "a/b", "a b", "ä"})
    @DisplayName("rejects names that cannot be folder names")
    void shouldRejectInvalidNames(final String name) {
        assertThatThrownBy(() -> application(name, "1", List.of(c("g:a")), null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("requires an absolute configuration file")
    void shouldRequireAbsoluteConfiguration() {
        assertThatThrownBy(() -> new Application("order", "1", List.of(c("g:a")), null, Path.of("dddlens.yaml"),
            output("order", false), null, false)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("knows whether a build runs before the analysis")
    void shouldKnowBuild() {
        final Build build = new Build(ROOT.resolve("order-service"), " mvn install ", null);
        final Application application = new Application("order", "1", List.of(c("g:a")), null,
            ROOT.resolve("order/dddlens.yaml"), output("order", false), build, true);

        assertThat(application.hasBuild()).isTrue();
        assertThat(application.build().command()).isEqualTo("mvn install");
        assertThat(application.build().timeoutOr(Duration.ofMinutes(30))).isEqualTo(Duration.ofMinutes(30));
        assertThat(application("order", "1", List.of(c("g:a")), null).hasBuild()).isFalse();
    }

    @Test
    @DisplayName("validates the build")
    void shouldValidateBuild() {
        assertThatThrownBy(() -> new Build(ROOT, " ", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Build(Path.of("rel"), "mvn", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Build(ROOT, "mvn", Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThat(new Build(ROOT, "mvn", Duration.ofSeconds(90)).timeoutOr(Duration.ofMinutes(30)))
            .isEqualTo(Duration.ofSeconds(90));
    }

    @Test
    @DisplayName("requires an absolute output directory")
    void shouldRequireAbsoluteOutput() {
        assertThatThrownBy(() -> new OutputLocation(Path.of("out"), true))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(new OutputLocation(ROOT.resolve("a/../b"), true).directory()).isEqualTo(ROOT.resolve("b"));
    }

    static Application application(final String name, final String version, final List<ArtifactCoordinate> analysis,
            final List<ArtifactCoordinate> classpath) {
        return new Application(name, version, analysis, classpath, ROOT.resolve(name + "/dddlens.yaml"),
            output(name, false), null, false);
    }

    static OutputLocation output(final String folder, final boolean explicit) {
        return new OutputLocation(ROOT.resolve(folder), explicit);
    }

    static ArtifactCoordinate c(final String text) {
        return ArtifactCoordinate.parse(text);
    }
}
