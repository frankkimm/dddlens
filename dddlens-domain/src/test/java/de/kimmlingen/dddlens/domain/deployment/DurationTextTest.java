package de.kimmlingen.dddlens.domain.deployment;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Durations as text")
class DurationTextTest {

    @Test
    @DisplayName("reads units and combinations of units")
    void shouldParseUnits() {
        assertThat(DurationText.parse("30s")).isEqualTo(Duration.ofSeconds(30));
        assertThat(DurationText.parse("1m30s")).isEqualTo(Duration.ofSeconds(90));
        assertThat(DurationText.parse("250ms")).isEqualTo(Duration.ofMillis(250));
        assertThat(DurationText.parse("1h")).isEqualTo(Duration.ofHours(1));
        assertThat(DurationText.parse("0.5s")).isEqualTo(Duration.ofMillis(500));
        assertThat(DurationText.parse("12")).isEqualTo(Duration.ofSeconds(12));
    }

    @Test
    @DisplayName("refuses what is no duration")
    void shouldRefuseOtherText() {
        assertThat(DurationText.parse("soon")).isNull();
        assertThat(DurationText.parse("3s later")).isNull();
        assertThat(DurationText.parse(" ")).isNull();
        assertThat(DurationText.parse(null)).isNull();
    }

    @Test
    @DisplayName("writes durations short")
    void shouldWriteShort() {
        assertThat(DurationText.of(Duration.ofSeconds(120))).isEqualTo("2m");
        assertThat(DurationText.of(Duration.ofSeconds(2))).isEqualTo("2s");
        assertThat(DurationText.of(Duration.ofMillis(250))).isEqualTo("250ms");
    }
}
