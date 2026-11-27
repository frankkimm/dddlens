package de.kimmlingen.dddlens.domain.analysis;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ProfileSelection")
class ProfileSelectionTest {

    private final ProfileSelection selection = new ProfileSelection();

    @Test
    @DisplayName("the profile with the best score wins if it is clear")
    void shouldChooseBestProfile() {
        final var result = selection.select(List.of(assessment("layered", 0.40), assessment("hexagonal", 0.90)),
            null);

        assertThat(result.profile()).isEqualTo("hexagonal");
        assertThat(result.status()).isEqualTo(AnalysisStatus.COMPLETE);
        assertThat(result.forced()).isFalse();
        assertThat(result.ranking()).extracting(ProfileAssessment::profile).containsExactly("hexagonal", "layered");
    }

    @Test
    @DisplayName("a profile given by the user wins, also against a better score")
    void shouldLetForcedProfileWin() {
        final var result = selection.select(List.of(assessment("layered", 0.95), assessment("hexagonal", 0.10)),
            "hexagonal");

        assertThat(result.profile()).isEqualTo("hexagonal");
        assertThat(result.forced()).isTrue();
        assertThat(result.status()).isEqualTo(AnalysisStatus.COMPLETE);
    }

    @Test
    @DisplayName("a best score below 0.60 makes the proposal partial")
    void shouldBePartialBelowMinimum() {
        final var result = selection.select(List.of(assessment("layered", 0.41), assessment("hexagonal", 0.12)),
            null);

        assertThat(result.profile()).isEqualTo("layered");
        assertThat(result.status()).isEqualTo(AnalysisStatus.PARTIAL);
    }

    @Test
    @DisplayName("a lead below 0.05 makes the proposal partial; exactly 0.60 and 0.05 are enough")
    void shouldBePartialWithoutLead() {
        assertThat(selection.select(List.of(assessment("a", 0.80), assessment("b", 0.77)), null).status())
            .isEqualTo(AnalysisStatus.PARTIAL);
        assertThat(selection.select(List.of(assessment("a", 0.60), assessment("b", 0.55)), null).status())
            .isEqualTo(AnalysisStatus.COMPLETE);
    }

    @Test
    @DisplayName("an unknown profile is rejected with the names of the available ones")
    void shouldRejectUnknownProfile() {
        assertThatThrownBy(() -> selection.select(List.of(assessment("layered", 0.5), assessment("hexagonal", 0.5)),
            "onion"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("'onion'")
            .hasMessageContaining("hexagonal, layered");
        assertThatThrownBy(() -> selection.select(List.of(), null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("equal scores are ranked by name")
    void shouldRankTiesByName() {
        final var result = selection.select(List.of(assessment("layered", 0.7), assessment("hexagonal", 0.7)),
            null);

        assertThat(result.profile()).isEqualTo("hexagonal");
        assertThat(result.status()).isEqualTo(AnalysisStatus.PARTIAL);
    }

    @Test
    @DisplayName("the score is coverage times the share of fulfilled mandatory characteristics")
    void shouldComputeScore() {
        final var assessment = new ProfileAssessment("hexagonal", 0.8, List.of(
            new ProfileCharacteristic("domain", true, true, "found"),
            new ProfileCharacteristic("ports", true, false, "none"),
            new ProfileCharacteristic("events", false, false, null)));

        assertThat(assessment.score()).isEqualTo(0.4);
        assertThat(new ProfileAssessment("x", 0.3, null).score()).isEqualTo(0.3);
        assertThat(new ProfileAssessment("x", 0.9, List.of(ProfileCharacteristic.excluding("aggregate", false, ""),
            new ProfileCharacteristic("ports", true, true, ""))).score()).isZero();
        assertThat(new ProfileAssessment("x", 0.9, List.of(ProfileCharacteristic.excluding("aggregate", true, "")))
            .score()).isEqualTo(0.9);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new ProfileCharacteristic("x", false, true, "", true))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProfileAssessment("x", 1.2, null)).isInstanceOf(IllegalArgumentException.class);
    }

    private static ProfileAssessment assessment(final String name, final double coverage) {
        return new ProfileAssessment(name, coverage, List.of());
    }
}
