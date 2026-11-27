package de.kimmlingen.dddlens.domain.workspace;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ArtifactCoordinate")
class ArtifactCoordinateTest {

    @Test
    @DisplayName("parses coordinates with and without version")
    void shouldParseCoordinates() {
        assertThat(ArtifactCoordinate.parse("com.example:order-domain:1.4.0"))
            .isEqualTo(new ArtifactCoordinate("com.example", "order-domain", "1.4.0"));
        assertThat(ArtifactCoordinate.parse(" com.example:order-domain ").version()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"com.example", "com.example:a:1:jar", "com.example:a:1:jar:tests", ":a:1", "g::1",
        "g:a b:1", "g:a:1 0"})
    @DisplayName("rejects other forms than groupId:artifactId[:version]")
    void shouldRejectOtherForms(final String text) {
        assertThatThrownBy(() -> ArtifactCoordinate.parse(text)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("treats a blank version as missing")
    void shouldTreatBlankVersionAsMissing() {
        assertThat(ArtifactCoordinate.parse("g:a:").hasVersion()).isFalse();
    }

    @Test
    @DisplayName("fills in the default version but keeps an own version")
    void shouldFillInDefaultVersion() {
        assertThat(ArtifactCoordinate.parse("g:a").withDefaultVersion("2.0").toString()).isEqualTo("g:a:2.0");
        assertThat(ArtifactCoordinate.parse("g:a:1.0").withDefaultVersion("2.0").toString()).isEqualTo("g:a:1.0");
    }

    @Test
    @DisplayName("identifies the artifact without version")
    void shouldIdentifyArtifactWithoutVersion() {
        assertThat(ArtifactCoordinate.parse("g:a:1.0").key()).isEqualTo("g:a");
        assertThat(ArtifactCoordinate.parse("g:a")).hasToString("g:a");
    }
}
