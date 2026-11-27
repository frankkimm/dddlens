package de.kimmlingen.dddlens.application.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Labels")
class LabelsTest {

    @Test
    @DisplayName("English and German bundles contain the same keys")
    void shouldHaveCompleteBundles() {
        assertThat(Labels.of("de").keys()).containsExactlyInAnyOrderElementsOf(Labels.of("en").keys());
    }

    @Test
    @DisplayName("formats arguments and falls back to English for unknown languages")
    void shouldFormatLabels() {
        assertThat(Labels.of("de").get("diagram.aggregate", "Order")).isEqualTo("Aggregat Order");
        assertThat(Labels.of("en").get("diagram.aggregate", "Order")).isEqualTo("Aggregate Order");
        assertThat(Labels.of("fr").get("legend")).isEqualTo("Legend");
        assertThat(Labels.of("en").get("unknown.key")).isEqualTo("unknown.key");
    }
}
