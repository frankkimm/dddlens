package de.kimmlingen.dddlens.domain.workspace;

import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("SystemRunRecord")
class SystemRunRecordTest {

    @Test
    @DisplayName("records a made and a failed overview, and nothing for a run without overview")
    void shouldRecordTheOverview() {
        assertThat(SystemRunRecord.of(new SystemResult(Path.of("out/system"), Path.of("out/system/index.html"), 2, 1,
            null, false))).hasValue(new SystemRunRecord(true, null));
        assertThat(SystemRunRecord.of(SystemResult.failed(Path.of("out/system"), "DDDLENS-003 cannot write")))
            .hasValue(new SystemRunRecord(false, "DDDLENS-003 cannot write"));
        assertThat(SystemRunRecord.of(SystemResult.skippedForSelection())).isEmpty();
        assertThat(SystemRunRecord.of(null)).isEmpty();
        assertThatThrownBy(() -> new SystemRunRecord(false, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SystemRunRecord(true, "x")).isInstanceOf(IllegalArgumentException.class);
    }
}
