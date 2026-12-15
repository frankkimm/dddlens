package de.kimmlingen.dddlens.adapter.in.web;

import de.kimmlingen.dddlens.domain.workspace.SystemResult;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Full runs of the web UI")
class FullRunsTest {

    @Test
    @DisplayName("takes a system overview that could not be made as failed, with the message of the command line")
    void shouldTakeTheOutcomeOfTheOverview() {
        final FullRuns.SystemStep failed = FullRuns.SystemStep.of(SystemResult.failed(Path.of("out/system"),
            "DDDLENS-007 the relation names an unknown client"));
        assertThat(failed).isEqualTo(new FullRuns.SystemStep("failed",
            "DDDLENS-007 the relation names an unknown client"));
        assertThat(failed.successful()).isFalse();

        // error findings leave a new overview: it was made
        final FullRuns.SystemStep made = FullRuns.SystemStep.of(new SystemResult(Path.of("out/system"),
            Path.of("out/system/index.html"), 3, 1, null, false));
        assertThat(made).isEqualTo(new FullRuns.SystemStep("success", null));
        assertThat(made.successful()).isTrue();

        assertThat(FullRuns.SystemStep.of(SystemResult.skippedForSelection())).isNull();
        assertThat(FullRuns.SystemStep.of(null)).isNull();
    }
}
