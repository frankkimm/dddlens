package de.kimmlingen.dddlens.worker.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Values of the process")
class DomainTest {

    @Test
    @DisplayName("has new findings only with differences")
    void shouldFindNewFindingsOnlyWithDifferences() {
        assertThat(new StateComparison("abc", "WORKING", 2).newFindings()).isTrue();
        assertThat(new StateComparison("abc", "WORKING", 0).newFindings()).isFalse();
        assertThatThrownBy(() -> new StateComparison("abc", "WORKING", -1))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("gives the failure of the analysis the code of the model")
    void shouldCarryTheCodeOfTheModel() {
        final AnalysisFailure failure = AnalysisFailure.of("orders", "RUN_FAILED");

        assertThat(failure.code()).isEqualTo("analyse-fehlgeschlagen");
        assertThat(failure.message()).isEqualTo("orders: RUN_FAILED");
        assertThat(new AnalysisFailure("x", null).message()).isEmpty();
    }
}
