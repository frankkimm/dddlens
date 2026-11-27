package de.kimmlingen.dddlens.domain.workspace;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("RunRecord")
class RunRecordTest {

    @Test
    @DisplayName("records success and failure and merges a run into earlier records")
    void shouldMergeARun() {
        final ApplicationResult ok = new ApplicationResult("order", Path.of("out/order"), null, null, null, null,
            null, 1, 0, 0);
        final ApplicationResult failed = new ApplicationResult("billing", Path.of("out/billing"),
            ApplicationFailure.of(FailureStage.BUILD, "exit code 1"), null, null, null, null, 0, 0, 0);

        final List<RunRecord> merged = RunRecord.merge(List.of(new RunRecord("billing", true, null, null),
            new RunRecord("stock", true, null, null), new RunRecord("gone", true, null, null)), List.of(ok, failed),
            List.of("order", "billing", "stock"));

        assertThat(merged).containsExactly(new RunRecord("billing", false, FailureStage.BUILD, "exit code 1"),
            new RunRecord("order", true, null, null), new RunRecord("stock", true, null, null));
        assertThatThrownBy(() -> new RunRecord("x", false, null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RunRecord(" ", true, null, null)).isInstanceOf(IllegalArgumentException.class);
    }
}
