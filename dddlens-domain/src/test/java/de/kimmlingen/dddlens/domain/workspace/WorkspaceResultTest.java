package de.kimmlingen.dddlens.domain.workspace;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.domain.workspace.ApplicationTest.ROOT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("WorkspaceResult")
class WorkspaceResultTest {

    private static final Path FILE = ROOT.resolve("dddlens-workspace.yaml");

    @Test
    @DisplayName("derives the outcome of an application from failure and warnings")
    void shouldDeriveOutcome() {
        assertThat(result("a", null, 0).outcome()).isEqualTo(ApplicationOutcome.SUCCESSFUL);
        assertThat(result("a", null, 3).outcome()).isEqualTo(ApplicationOutcome.WITH_FINDINGS);
        assertThat(result("a", ApplicationFailure.of(FailureStage.RESOLUTION, "missing g:a:1"), 3).outcome())
            .isEqualTo(ApplicationOutcome.FAILED);
    }

    @Test
    @DisplayName("is successful only if no application failed")
    void shouldBeSuccessfulWithoutFailure() {
        final ApplicationResult failed = result("b", new ApplicationFailure(FailureStage.BUILD, "exit code 1",
            List.of("[ERROR] compilation")), 0);

        assertThat(new WorkspaceResult(FILE, List.of(result("a", null, 2)), null).successful()).isTrue();
        final WorkspaceResult result = new WorkspaceResult(FILE, List.of(result("a", null, 0), failed), null);
        assertThat(result.successful()).isFalse();
        assertThat(result.failedCount()).isOne();
        assertThat(result.withIndex(ROOT.resolve("index.html")).index()).isEqualTo(ROOT.resolve("index.html"));
        assertThat(failed.failure().logTail()).containsExactly("[ERROR] compilation");
    }

    @Test
    @DisplayName("validates its components")
    void shouldValidateComponents() {
        assertThatThrownBy(() -> new ApplicationResult("a", ROOT, null, null, null, null, null, -1, 0, 0))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ApplicationFailure.of(FailureStage.BUILD, ""))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(new WorkspaceResult(FILE, null, null).applications()).isEmpty();
        assertThat(new ApplicationFailure(FailureStage.GENERATION, "broken", null).logTail()).isEmpty();
    }

    private static ApplicationResult result(final String name, final ApplicationFailure failure,
            final long warnings) {
        return new ApplicationResult(name, ROOT.resolve(name), failure, null, null, null, null, 0, 0, warnings);
    }
}
