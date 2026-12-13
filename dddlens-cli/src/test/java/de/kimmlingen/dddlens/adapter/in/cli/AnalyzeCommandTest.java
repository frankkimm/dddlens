package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.analysis.port.in.AnalysisResult;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeWorkspaceCommand;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeWorkspaceUseCase;
import de.kimmlingen.dddlens.application.analysis.port.in.WorkspaceAnalysisResult;
import de.kimmlingen.dddlens.application.analysis.port.in.WorkspaceAnalysisResult.ApplicationAnalysis;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.analysis.AnalysisStatus;
import de.kimmlingen.dddlens.domain.deployment.DeploymentSettings;
import de.kimmlingen.dddlens.domain.workspace.ApplicationFailure;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AnalyzeCommand")
class AnalyzeCommandTest {

    private static final Path DIRECTORY = Path.of("").toAbsolutePath().resolve("ws");
    private static final Path FILE = DIRECTORY.resolve("dddlens-workspace.yaml");

    private final StringWriter out = new StringWriter();
    private final StringWriter err = new StringWriter();
    private final List<AnalyzeWorkspaceCommand> commands = new ArrayList<>();
    private List<ApplicationAnalysis> results = List.of();
    private RuntimeException failure;

    private final AnalyzeWorkspaceUseCase useCase = command -> {
        commands.add(command);
        if (failure != null) {
            throw failure;
        }
        results.forEach(application -> {
            if (application.failure() == null) {
                command.progress().applicationAnalysed(application.name(), application.result());
            } else {
                command.progress().applicationFailed(application.name(), application.failure());
            }
        });
        return new WorkspaceAnalysisResult(command.workspaceFile(), results);
    };

    @Test
    @DisplayName("passes workspace file, applications and options to the use case")
    void shouldPassOptions() {
        results = List.of(written("order"));

        final int exit = run("analyze", FILE.toString(), "order", "billing", "--profile", "layered",
            "--base-package", "com.example", "--language", "de", "--no-build", "--build-timeout", "5m", "-v",
            "--local-repository", "repo", "--settings", "settings.xml");

        assertThat(exit).isZero();
        final AnalyzeWorkspaceCommand command = commands.getFirst();
        assertThat(command.workspaceFile()).isEqualTo(FILE);
        assertThat(command.applications()).containsExactlyInAnyOrder("order", "billing");
        assertThat(command.options().profile()).isEqualTo("layered");
        assertThat(command.options().basePackage()).isEqualTo("com.example");
        assertThat(command.options().language()).isEqualTo("de");
        assertThat(command.runOptions().skipBuilds()).isTrue();
        assertThat(command.runOptions().verbose()).isTrue();
        assertThat(command.runOptions().defaultBuildTimeout()).hasMinutes(5);
        assertThat(command.runOptions().repository().localRepository()).isEqualTo(Path.of("repo"));
        assertThat(command.runOptions().source()).isNull();
        assertThat(command.runOptions().fetch()).isTrue();
    }

    @Test
    @DisplayName("passes the choice of sources, the folder for copies and switching off fetching")
    void shouldPassSourceOptions() {
        results = List.of(written("order"));

        final int exit = run("analyze", FILE.toString(), "--source", "Sources", "--checkouts", "copies",
            "--no-fetch");

        assertThat(exit).isZero();
        final AnalyzeWorkspaceCommand command = commands.getFirst();
        assertThat(command.runOptions().source()).isEqualTo(
            de.kimmlingen.dddlens.domain.workspace.SourceSelection.SOURCES);
        assertThat(command.runOptions().checkouts()).isEqualTo(Path.of("copies").toAbsolutePath());
        assertThat(command.runOptions().fetch()).isFalse();
        assertThat(run("analyze", FILE.toString(), "--source", "jars")).isEqualTo(2);
    }

    @Test
    @DisplayName("prints a line per application and a summary")
    void shouldPrintLinesAndSummary() {
        results = List.of(written("order-service"), proposed("billing"), partial("legacy"));

        final int exit = run("analyze", FILE.toString());

        assertThat(out.toString()).contains(
            "[order-service] analysis: profile hexagonal (0.93), 41 of 44 types with a role, 3 open",
            "[order-service] wrote order-service/dddlens.yaml",
            "[billing] analysis: profile hexagonal (0.88), agreement with the configuration 97.5 % (3 deviations)",
            "[billing] wrote billing/analysis/dddlens.proposed.yaml",
            "[legacy] analysis: partial - profile layered (0.41), only certain roles; see"
                + " legacy/analysis/analysis-report.md",
            "Summary",
            "  order-service  complete   configuration written",
            "  billing        complete   proposal written, agreement 97.5 %",
            "  legacy         partial    see legacy/analysis/analysis-report.md");
        assertThat(exit).isEqualTo(AnalyzeCommand.PARTIAL);
    }

    @Test
    @DisplayName("ends with 1 if an application failed, also with a partial proposal")
    void shouldPreferFailureOverPartial() {
        results = List.of(partial("legacy"), new ApplicationAnalysis("order", DIRECTORY.resolve("order"), null,
            new ApplicationFailure(FailureStage.BUILD, "build failed", List.of("[ERROR] boom")), false));

        assertThat(run("analyze", FILE.toString())).isEqualTo(RunCommand.FAILED);
        assertThat(out.toString()).contains("[order] failed - build: build failed", "    [ERROR] boom",
            "  order   failed     build: build failed");
    }

    @Test
    @DisplayName("ends with 2 for invalid input: workspace, profile, base package or language")
    void shouldMapInvalidInput() {
        failure = new DddlensException(DddlensException.INVALID_INPUT, "Unknown architecture profile 'onion';"
            + " available: hexagonal, hexagonal-application, layered.");
        assertThat(run("analyze", FILE.toString(), "--profile", "onion")).isEqualTo(RunCommand.INVALID_INPUT);
        assertThat(err.toString()).contains("available: hexagonal, hexagonal-application, layered");

        failure = new DddlensException(DddlensException.INVALID_WORKSPACE, "Invalid workspace");
        assertThat(run("analyze", FILE.toString())).isEqualTo(RunCommand.INVALID_INPUT);

        failure = new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot write");
        assertThat(run("analyze", FILE.toString())).isEqualTo(RunCommand.FAILED);

        failure = null;
        assertThat(run("analyze", FILE.toString(), "--language", "fr")).isEqualTo(RunCommand.INVALID_INPUT);

        results = List.of(new ApplicationAnalysis("order", DIRECTORY.resolve("order"), null,
            ApplicationFailure.of(FailureStage.CONFIGURATION, "The base package cannot be determined"), true));
        assertThat(run("analyze", FILE.toString())).isEqualTo(RunCommand.INVALID_INPUT);
    }

    @Test
    @DisplayName("uses the workspace file in the working directory by default")
    void shouldUseDefaultWorkspaceFile() {
        run("analyze");

        assertThat(commands.getFirst().workspaceFile()).isEqualTo(Path.of("dddlens-workspace.yaml")
            .toAbsolutePath().normalize());
    }

    private int run(final String... args) {
        commands.clear();
        return DddlensCommand.execute(args, new PrintWriter(out, true), new PrintWriter(err, true), () -> {
            throw new IllegalStateException("not used");
        }, () -> {
            throw new IllegalStateException("not used");
        }, () -> {
            throw new IllegalStateException("not used");
        }, () -> useCase);
    }

    private static ApplicationAnalysis written(final String name) {
        return new ApplicationAnalysis(name, DIRECTORY.resolve(name), new AnalysisResult(AnalysisStatus.COMPLETE,
            "hexagonal", 0.93, DIRECTORY.resolve(name).resolve("dddlens.yaml"), null, report(name), null, null, 0,
            44, 41, 3, null), null, false);
    }

    private static ApplicationAnalysis proposed(final String name) {
        return new ApplicationAnalysis(name, DIRECTORY.resolve(name), new AnalysisResult(AnalysisStatus.COMPLETE,
            "hexagonal", 0.88, null, DIRECTORY.resolve(name).resolve("analysis/dddlens.proposed.yaml"), report(name),
            null, 0.975, 3, 120, 118, 2, null), null, false);
    }

    private static ApplicationAnalysis partial(final String name) {
        return new ApplicationAnalysis(name, DIRECTORY.resolve(name), new AnalysisResult(AnalysisStatus.PARTIAL,
            "layered", 0.41, null, DIRECTORY.resolve(name).resolve("analysis/dddlens.proposed.yaml"), report(name),
            null, null, 0, 10, 5, 5, "invalid"), null, false);
    }

    @Test
    @DisplayName("prints found frontends as entries to copy into the workspace file")
    void shouldPrintFoundFrontends() {
        final StringWriter text = new StringWriter();
        try (PrintWriter out = new PrintWriter(text)) {
            AnalyzeCommand.frontends(out, List.of(new WorkspaceAnalysisResult.FrontendProposal("web-app",
                "../core/web-app", "angular", List.of("../api/orders.yaml"), List.of(
                    new WorkspaceAnalysisResult.PrefixProposal("/api/core", "core", "", "http://localhost:8080"),
                    new WorkspaceAnalysisResult.PrefixProposal("/api/x", null, null, "http://localhost:9999")))));
        }

        assertThat(text.toString().replace("\r", "")).contains("frontends:\n  - name: web-app    # angular\n"
            + "    directory: ../core/web-app\n    apis:\n      - ../api/orders.yaml\n    prefixes:\n"
            + "      - { prefix: /api/core, application: core, rewrite: \"\" }\n"
            + "      - { prefix: /api/x }    # application unknown, target http://localhost:9999\n");
        final StringWriter none = new StringWriter();
        try (PrintWriter out = new PrintWriter(none)) {
            AnalyzeCommand.frontends(out, List.of());
        }
        assertThat(none.toString()).isEmpty();
    }

    @Test
    @DisplayName("prints found AsyncAPI descriptions as entries apis of the applications")
    void shouldPrintFoundContracts() {
        final StringWriter text = new StringWriter();
        try (PrintWriter out = new PrintWriter(text)) {
            AnalyzeCommand.contracts(out, List.of(new WorkspaceAnalysisResult.ContractProposal("shop", List.of(
                new de.kimmlingen.dddlens.domain.workspace.ApiSource(
                    de.kimmlingen.dddlens.domain.workspace.ApiSource.Kind.FILE, "../shop/events.yaml"),
                new de.kimmlingen.dddlens.domain.workspace.ApiSource(
                    de.kimmlingen.dddlens.domain.workspace.ApiSource.Kind.ARTIFACT, "com.example:events:1.0")))));
        }

        assertThat(text.toString().replace("\r", "")).contains("  - name: shop\n    apis:\n"
            + "      - ../shop/events.yaml\n      - { artifact: com.example:events:1.0 }\n");
        final StringWriter none = new StringWriter();
        try (PrintWriter out = new PrintWriter(none)) {
            AnalyzeCommand.contracts(out, List.of());
        }
        assertThat(none.toString()).isEmpty();
    }

    @Test
    @DisplayName("prints found definitions of deliveries and charts as the section deployments")
    void shouldPrintFoundDeployments() {
        final StringWriter text = new StringWriter();
        try (PrintWriter out = new PrintWriter(text)) {
            AnalyzeCommand.deployments(out, List.of(
                new DeploymentSettings.Source("../deploy", "HEAD", List.of("apps"), null),
                new DeploymentSettings.Source("../order", "HEAD", null, List.of(new DeploymentSettings.ChartSetting(
                    "helm/order", List.of(new DeploymentSettings.ChartEnvironment("test", null,
                        List.of("helm/order/values-test.yaml")), new DeploymentSettings.ChartEnvironment("default",
                            null, List.of())))))));
        }

        assertThat(text.toString().replace("\r", "")).contains("deployments:\n  sources:\n"
            + "    - repository: ../deploy\n      ref: HEAD\n      paths: [apps]\n"
            + "    - repository: ../order\n      ref: HEAD\n      charts:\n        - path: helm/order\n"
            + "          environments:\n            - { name: test, values: [helm/order/values-test.yaml] }\n"
            + "            - { name: default }\n");
        final StringWriter none = new StringWriter();
        try (PrintWriter out = new PrintWriter(none)) {
            AnalyzeCommand.deployments(out, List.of());
        }
        assertThat(none.toString()).isEmpty();
    }

    private static Path report(final String name) {
        return DIRECTORY.resolve(name).resolve("analysis/analysis-report.md");
    }
}
