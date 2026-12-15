package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.workspace.model.BuildRun;
import de.kimmlingen.dddlens.application.workspace.port.in.WorkspaceProgress.Step;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.SystemResult;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ConsoleProgress")
class ConsoleProgressTest {

    private static final Path DIR = Path.of("").toAbsolutePath().resolve("docs");

    private final StringWriter text = new StringWriter();

    private final AtomicLong clock = new AtomicLong();

    @Test
    @DisplayName("shows an overwritten status line with step, time and Maven module on a terminal")
    void shouldShowStatusLineOnTerminal() {
        final ConsoleProgress progress = progress(true, 60);

        progress.stepStarted("core", Step.BUILD);
        advance(Duration.ofSeconds(65));
        progress.buildActivity("core", "[INFO] Building order-adapter-rest 1.0.0-SNAPSHOT                  [4/9]");
        progress.buildFinished("core", new BuildRun(0, false, Duration.ofSeconds(72), DIR.resolve("b.log"),
            List.of()));
        progress.stepStarted("core", Step.ANALYSIS);
        progress.applicationFinished(new ApplicationResult("core", DIR.resolve("core"), null, null, null, null,
            null, 46, 0, 0));

        assertThat(text.toString()).isEqualTo(
            "\r[core] building ... 0m00s"
                + "\r[core] building ... 1m05s  order-adapter-rest [4/9]"
                + "\r" + " ".repeat(51) + "\r[core] build ok (1m12s)" + System.lineSeparator()
                + "\r[core] analysing ... 0m00s"
                + "\r" + " ".repeat(26) + "\r[core] 46 files -> core/" + System.lineSeparator());
    }

    @Test
    @DisplayName("shows how many items of the step are done and which one runs, at most every 200 ms")
    void shouldShowStepProgressOnTerminal() {
        final ConsoleProgress progress = progress(true, 80);

        progress.stepStarted("core", Step.ANALYSIS);
        progress.stepProgress("core", Step.ANALYSIS, 1, 10, "com.example.A");
        advance(Duration.ofMillis(300));
        progress.stepProgress("core", Step.OUTPUT, 5, 10, "other step");
        progress.stepProgress("core", Step.ANALYSIS, 2, 10, "com.example.B");
        progress.stepProgress("core", Step.ANALYSIS, 10, 10, null);

        assertThat(text.toString()).isEqualTo("\r[core] analysing ... 0m00s"
            + "\r[core] analysing ... 0m00s  2/10  com.example.B"
            + "\r[core] analysing ... 0m00s  10/10" + " ".repeat(14));
    }

    @Test
    @DisplayName("redraws the status line on every tick, so that the time runs on, and nothing between applications")
    void shouldRedrawStatusOnTick() {
        final ConsoleProgress progress = progress(true, 80);

        progress.stepStarted("core", Step.RESOLUTION);
        advance(Duration.ofSeconds(2));
        progress.tick();
        progress.applicationFinished(new ApplicationResult("core", DIR.resolve("core"), null, null, null, null,
            null, 3, 0, 0));
        progress.tick();

        assertThat(text.toString()).isEqualTo("\r[core] resolving artifacts ... 0m00s"
            + "\r[core] resolving artifacts ... 0m02s"
            + "\r" + " ".repeat(36) + "\r[core] 3 files -> core/" + System.lineSeparator());
    }

    @Test
    @DisplayName("writes nothing for the progress of a step without a terminal")
    void shouldIgnoreStepProgressWithoutTerminal() {
        final ConsoleProgress progress = progress(false, 80);

        progress.stepStarted("core", Step.ANALYSIS);
        progress.stepProgress("core", Step.ANALYSIS, 1, 10, "com.example.A");
        progress.tick();

        assertThat(text.toString()).isEqualTo("[core] analysing ..." + System.lineSeparator());
    }

    @Test
    @DisplayName("names an application read only for the use case continuations")
    void shouldNameContextApplications() {
        final ConsoleProgress progress = progress(false, 80);

        progress.contextStarted("billing");
        progress.contextFinished("billing", true);
        progress.contextStarted("legacy");
        progress.contextFinished("legacy", false);

        assertThat(text.toString().lines().toList()).containsExactly(
            "[billing] reading for use case continuations ...",
            "[billing] read for use case continuations",
            "[legacy] reading for use case continuations ...",
            "[legacy] could not be read for use case continuations");
    }

    @Test
    @DisplayName("shows the reading of a context application in the status line on a terminal")
    void shouldShowContextOnTerminal() {
        final ConsoleProgress progress = progress(true, 80);

        progress.contextStarted("billing");
        progress.contextFinished("billing", true);

        assertThat(text.toString()).isEqualTo("\r[billing] reading for use case continuations ... 0m00s"
            + "\r" + " ".repeat(54) + "\r[billing] read for use case continuations" + System.lineSeparator());
    }

    @Test
    @DisplayName("names the reading of the deliveries and how many were rendered")
    void shouldNameDeliveries() {
        final ConsoleProgress progress = progress(false, 80);

        progress.deliveriesStarted();
        progress.deliveriesProgress(1, 3, "order-test");
        progress.deliveriesFinished(3, 2);
        progress.deliveriesFinished(1, 1);

        assertThat(text.toString().lines().toList()).containsExactly("[system] reading deliveries ...",
            "[system] 3 deliveries read, 2 rendered", "[system] 1 delivery read, 1 rendered");
    }

    @Test
    @DisplayName("shows the delivery being rendered in the status line on a terminal")
    void shouldShowDeliveriesOnTerminal() {
        final ConsoleProgress progress = progress(true, 80);

        progress.deliveriesStarted();
        progress.deliveriesProgress(1, 3, "order-test");
        progress.tick();

        assertThat(text.toString()).endsWith("\r[system] reading deliveries ... 0m00s  1/3  order-test");
    }

    @Test
    @DisplayName("writes the outcome of the system overview in ASCII, with its folder only if it was written")
    void shouldWriteSystemOverview() {
        final ConsoleProgress progress = progress(false, 80);

        progress.systemFinished(new SystemResult(DIR.resolve("system"), null, 2, 0, null, false));
        progress.systemFinished(new SystemResult(DIR.resolve("system"), null, 3, 1, null, false));
        progress.systemFinished(SystemResult.failed(DIR.resolve("system"), "boom"));
        progress.systemFinished(SystemResult.skippedForSelection());

        assertThat(text.toString().lines().toList()).containsExactly(
            "[system] overview with findings - 2 finding(s) -> system/",
            "[system] overview written - 1 error finding(s) -> system/",
            "[system] overview failed - boom",
            "[system] overview not made in this run (selected applications only)");
    }

    @Test
    @DisplayName("replaces dash, ellipsis and arrow by ASCII")
    void shouldWriteAscii() {
        assertThat(ConsoleProgress.ascii("a – b — c… d → e")).isEqualTo("a - b - c... d -> e");
        assertThat(ConsoleProgress.ascii(null)).isNull();
    }

    @Test
    @DisplayName("names an application read from its sources, so that a fallback from missing classes shows")
    void shouldNameSourcesAsBasis() {
        final ConsoleProgress progress = progress(false, 0);

        progress.applicationFinished(new ApplicationResult("core", DIR.resolve("core"), null, null, null, null,
            null, 46, 0, 2, null, true));

        assertThat(text.toString()).isEqualTo("[core] 46 files -> core/ from sources (2 warning(s))"
            + System.lineSeparator());
    }

    @Test
    @DisplayName("cuts the status line at the width of the terminal and blanks a longer previous status")
    void shouldFitStatusLine() {
        final ConsoleProgress progress = progress(true, 40);

        progress.stepStarted("application-with-long-name", Step.RESOLUTION);
        progress.stepStarted("a", Step.OUTPUT);

        assertThat(text.toString()).isEqualTo("\r[application-with-long-name] resolving a"
            + "\r[a] writing outputs ... 0m00s" + " ".repeat(11));
    }

    @Test
    @DisplayName("writes step lines and a sign of life every 30 seconds without a terminal")
    void shouldWriteStepsWithoutTerminal() {
        final ConsoleProgress progress = progress(false, 60);

        progress.stepStarted("core", Step.BUILD);
        advance(Duration.ofSeconds(10));
        progress.buildActivity("core", "[INFO] Building order-domain 1.0.0-SNAPSHOT [1/9]");
        advance(Duration.ofSeconds(25));
        progress.buildActivity("core", "[INFO] Building order-application 1.0.0-SNAPSHOT [2/9]");
        advance(Duration.ofSeconds(5));
        progress.buildActivity("core", "[INFO] compiling");
        progress.stepStarted("core", Step.RESOLUTION);

        assertThat(text.toString()).as("no carriage return except in line separators")
            .doesNotContainPattern("\r(?!\n)");
        assertThat(text.toString().lines().toList()).containsExactly(
            "[core] building ...",
            "[core] still building (0m35s, order-application [2/9])",
            "[core] resolving artifacts ...");
    }

    @Test
    @DisplayName("keeps passed on build lines above the status line")
    void shouldKeepBuildLinesAboveStatus() {
        final ConsoleProgress progress = progress(true, 60);

        progress.stepStarted("core", Step.BUILD);
        progress.buildOutputLine("core", "[INFO] Scanning for projects...");

        assertThat(text.toString()).isEqualTo("\r[core] building ... 0m00s"
            + "\r" + " ".repeat(25) + "\r[core] [INFO] Scanning for projects..." + System.lineSeparator()
            + "\r[core] building ... 0m00s");
    }

    @Test
    @DisplayName("names every step")
    void shouldNameSteps() {
        assertThat(List.of(Step.values())).extracting(ConsoleProgress::verb)
            .containsExactly("building", "resolving artifacts", "analysing", "writing outputs");
        assertThat(new ConsoleProgress(new PrintWriter(text), DIR)).isNotNull();
    }

    private ConsoleProgress progress(final boolean terminal, final int width) {
        return new ConsoleProgress(new PrintWriter(text), DIR, terminal, clock::get, width);
    }

    private void advance(final Duration duration) {
        clock.addAndGet(duration.toNanos());
    }
}
