package de.kimmlingen.dddlens.application.workspace.usecase;

import de.kimmlingen.dddlens.application.adaptermodel.service.AdapterModelService;
import de.kimmlingen.dddlens.application.diagrams.service.DocumentationService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.RoleSourceResult;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceContext;
import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.application.rolemodel.port.out.RoleSourcePort;
import de.kimmlingen.dddlens.application.rolemodel.service.ModelAssemblyService;
import de.kimmlingen.dddlens.application.testsupport.RenderingFixture;
import de.kimmlingen.dddlens.application.workspace.model.BuildRun;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.application.workspace.port.in.WorkspaceProgress;
import de.kimmlingen.dddlens.application.workspace.port.in.WorkspaceProgress.Step;
import de.kimmlingen.dddlens.application.workspace.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.application.workspace.port.out.BuildPort;
import de.kimmlingen.dddlens.application.workspace.service.SystemOverviewService;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import de.kimmlingen.dddlens.domain.system.SystemAssembler;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ApplicationOutcome;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.Build;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import de.kimmlingen.dddlens.domain.workspace.OutputLocation;
import de.kimmlingen.dddlens.domain.workspace.SystemResult;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("RunWorkspaceHandler")
class RunWorkspaceHandlerTest {

    private static final Path ROOT = Path.of("").toAbsolutePath().getRoot().resolve("docs");

    private static final Path FILE = ROOT.resolve("dddlens-workspace.yaml");

    private static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");

    private final List<String> events = new ArrayList<>();

    private final List<Path> configurations = new ArrayList<>();

    private final List<Path> outputs = new ArrayList<>();

    private final List<WorkspaceResult> pages = new ArrayList<>();

    private boolean withErrorFinding;

    private boolean withWarningFinding;

    private final WorkspaceProgress progress = new WorkspaceProgress() {
        @Override
        public void applicationStarted(final String application) {
            events.add("start " + application);
        }

        @Override
        public void applicationFinished(final ApplicationResult result) {
            events.add("finish " + result.name() + " " + result.outcome());
        }

        @Override
        public void buildOutputLine(final String application, final String line) {
            events.add("line " + application + " " + line);
        }

        @Override
        public void buildFinished(final String application, final BuildRun build) {
            events.add("built " + application + " " + build.exitCode());
        }

        @Override
        public void stepStarted(final String application, final Step step) {
            steps.add(application + " " + step);
        }

        @Override
        public void buildActivity(final String application, final String line) {
            steps.add(application + " activity " + line);
        }

        @Override
        public void systemFinished(final SystemResult result) {
            systems.add(result);
        }
    };

    private final List<String> steps = new ArrayList<>();

    private final List<SystemResult> systems = new ArrayList<>();

    private final List<String> systemApplications = new ArrayList<>();

    @Test
    @DisplayName("reports the start of every step and every build line as activity, also without verbose output")
    void shouldReportSteps() {
        handler(workspace(built("order", null), app("billing", "1", "g:b")), new RenderingFixture())
            .execute(new RunWorkspaceCommand(FILE, null, RunOptions.DEFAULT, progress));

        assertThat(steps).containsExactly("order BUILD", "order activity [INFO] BUILD SUCCESS", "order RESOLUTION",
            "order ANALYSIS", "order OUTPUT", "billing RESOLUTION", "billing ANALYSIS", "billing OUTPUT");
        assertThat(events).noneMatch(event -> event.startsWith("line "));
    }

    private BuildPort buildPort = (build, timeout, log, lines) -> {
        events.add("build " + build.command() + " in " + build.directory() + " within " + timeout + " to " + log);
        lines.accept("[INFO] BUILD SUCCESS");
        return new BuildRun(0, false, Duration.ofSeconds(5), log, List.of("[INFO] BUILD SUCCESS"));
    };

    @Test
    @DisplayName("builds an application before resolving its artifacts and records the build log")
    void shouldBuildBeforeResolution() {
        final Workspace workspace = workspace(built("order", Duration.ofMinutes(5)), built("billing", null));

        final WorkspaceResult result = handler(workspace, new RenderingFixture()).execute(new RunWorkspaceCommand(
            FILE, null, new RunOptions(false, true, Duration.ofMinutes(10), null), progress));

        assertThat(events).filteredOn(event -> !event.startsWith("resolve")).containsExactly(
            "start order", "build mvn install in " + ROOT.resolve("order-service") + " within PT5M to "
                + ROOT.resolve("out/order/build.log"),
            "line order [INFO] BUILD SUCCESS", "built order 0", "finish order SUCCESSFUL",
            "start billing", "build mvn install in " + ROOT.resolve("billing-service") + " within PT10M to "
                + ROOT.resolve("out/billing/build.log"),
            "line billing [INFO] BUILD SUCCESS", "built billing 0", "finish billing SUCCESSFUL");
        assertThat(events.indexOf("built order 0")).isLessThan(events.indexOf(
            events.stream().filter(event -> event.startsWith("resolve")).findFirst().orElseThrow()));
        assertThat(result.applications().getFirst().buildLog()).isEqualTo(ROOT.resolve("out/order/build.log"));
        assertThat(result.applications().getFirst().buildDuration()).isEqualTo(Duration.ofSeconds(5));
    }

    @Test
    @DisplayName("runs no build when builds are switched off, and passes no lines without verbose output")
    void shouldSkipBuilds() {
        final Workspace workspace = workspace(built("order", null));

        handler(workspace, new RenderingFixture())
            .execute(new RunWorkspaceCommand(FILE, null, new RunOptions(true, true, null, null), progress));
        handler(workspace, new RenderingFixture())
            .execute(new RunWorkspaceCommand(FILE, null, RunOptions.DEFAULT, progress));

        assertThat(events).filteredOn(event -> event.startsWith("build ")).hasSize(1);
        assertThat(events).noneMatch(event -> event.startsWith("line "));
    }

    @Test
    @DisplayName("reports a failed or timed out build with its last lines and documents nothing for it")
    void shouldReportFailedBuild() {
        buildPort = (build, timeout, log, lines) -> "billing-service".equals(build.directory().getFileName()
            .toString()) ? new BuildRun(-1, true, timeout, log, List.of())
                : new BuildRun(1, false, Duration.ofSeconds(3), log, List.of("[ERROR] COMPILATION ERROR"));

        final WorkspaceResult result = handler(workspace(built("order", null), built("billing", null)),
            new RenderingFixture()).execute(new RunWorkspaceCommand(FILE, null, null, progress));

        assertThat(events).noneMatch(event -> event.startsWith("resolve"));
        assertThat(result.applications()).allSatisfy(app -> {
            assertThat(app.failure().stage()).isEqualTo(FailureStage.BUILD);
            assertThat(app.buildLog()).isEqualTo(ROOT.resolve("out/" + app.name() + "/build.log"));
        });
        assertThat(result.applications().get(0).failure().message())
            .isEqualTo("build 'mvn install' ended with exit code 1; see build.log");
        assertThat(result.applications().get(0).failure().logTail()).containsExactly("[ERROR] COMPILATION ERROR");
        assertThat(result.applications().get(1).failure().message())
            .startsWith("build 'mvn install' exceeded its time limit of PT30M");
    }

    @Test
    @DisplayName("reports a build that cannot be started")
    void shouldReportUnstartableBuild() {
        buildPort = (build, timeout, log, lines) -> {
            throw new DddlensException(DddlensException.BUILD_FAILED, "project directory missing");
        };

        final WorkspaceResult result = handler(workspace(built("order", null)), new RenderingFixture())
            .execute(new RunWorkspaceCommand(FILE, null, null, progress));

        assertThat(result.applications().getFirst().failure()).satisfies(failure -> {
            assertThat(failure.stage()).isEqualTo(FailureStage.BUILD);
            assertThat(failure.message()).contains("DDDLENS-006 project directory missing");
        });
    }

    private ArtifactResolutionPort resolution = (analysis, classpath, repository) -> {
        events.add("resolve " + analysis + " " + classpath + " " + repository.localRepository());
        return new AnalysisInput(List.of(ROOT.resolve("domain.jar")), List.of());
    };

    @Test
    @DisplayName("documents every application into its output directory and writes the entry page")
    void shouldDocumentEveryApplication() {
        final Workspace workspace = workspace(app("order", "1.4.0", "g:order-domain"), app("billing", null,
            "g:billing-domain:2.0"));
        final RunOptions options = new RunOptions(false, false, null,
            new RepositorySettings(ROOT.resolve("repo"), null));

        final WorkspaceResult result = handler(workspace, new RenderingFixture())
            .execute(new RunWorkspaceCommand(FILE, null, options, progress));

        assertThat(events).containsExactly(
            "start order", "resolve [g:order-domain:1.4.0] [g:order-adapter:1.4.0] " + ROOT.resolve("repo"),
            "finish order SUCCESSFUL",
            "start billing", "resolve [g:billing-domain:2.0] [] " + ROOT.resolve("repo"),
            "finish billing SUCCESSFUL");
        assertThat(configurations).containsExactly(ROOT.resolve("order/dddlens.yaml"),
            ROOT.resolve("billing/dddlens.yaml"));
        assertThat(outputs).containsExactly(ROOT.resolve("out/order"), ROOT.resolve("out/billing"));
        assertThat(result.successful()).isTrue();
        assertThat(result.index()).isEqualTo(ROOT.resolve("index.html"));
        assertThat(result.applications()).first().satisfies(order -> {
            assertThat(order.index()).isEqualTo(ROOT.resolve("out/order/index.html"));
            assertThat(order.report()).isEqualTo(ROOT.resolve("out/order/report.md"));
            assertThat(order.fileCount()).isEqualTo(2);
            assertThat(order.buildLog()).isNull();
        });
        assertThat(pages).singleElement().satisfies(page -> assertThat(page.applications()).hasSize(2));
        assertThat(systemApplications).containsExactly("billing", "order");
        assertThat(result.system()).isEqualTo(systems.getFirst());
        assertThat(result.system().outcome()).isEqualTo(SystemResult.SystemOutcome.SUCCESSFUL);
        assertThat(result.system().report()).isEqualTo(ROOT.resolve("system/index.html"));
    }

    @Test
    @DisplayName("documents only the selected applications")
    void shouldDocumentSelectedApplications() {
        final Workspace workspace = workspace(app("order", "1", "g:a"), app("billing", "1", "g:b"));

        final WorkspaceResult result = handler(workspace, new RenderingFixture())
            .execute(new RunWorkspaceCommand(FILE, Set.of("billing"), null, progress));

        assertThat(result.applications()).extracting(ApplicationResult::name).containsExactly("billing");
        assertThat(events).filteredOn(event -> event.startsWith("start")).containsExactly("start billing");
        assertThat(systemApplications).isEmpty();
        assertThat(result.system().outcome()).isEqualTo(SystemResult.SystemOutcome.SKIPPED);
        assertThat(systems).containsExactly(result.system());
    }

    @Test
    @DisplayName("rejects an invalid workspace or an unknown application before processing anything")
    void shouldRejectInvalidWorkspace() {
        final Workspace duplicate = workspace(app("order", "1", "g:a"), app("order", "1", "g:b"));
        final Workspace valid = workspace(app("order", "1", "g:a"));

        assertThatThrownBy(() -> handler(duplicate, new RenderingFixture())
            .execute(new RunWorkspaceCommand(FILE, null, null, progress)))
            .isInstanceOf(DddlensException.class).hasMessageContaining("DDDLENS-004")
            .hasMessageContaining("order: the name is used more than once");
        assertThatThrownBy(() -> handler(valid, new RenderingFixture())
            .execute(new RunWorkspaceCommand(FILE, Set.of("invoice"), null, progress)))
            .isInstanceOf(DddlensException.class).hasMessageContaining("DDDLENS-004")
            .hasMessageContaining("invoice");
        assertThat(events).isEmpty();
        assertThat(pages).isEmpty();
    }

    @Test
    @DisplayName("keeps a resolution failure to its application and documents the others")
    void shouldIsolateResolutionFailure() {
        resolution = (analysis, classpath, repository) -> {
            if (analysis.getFirst().artifactId().equals("missing")) {
                throw new DddlensException(DddlensException.UNRESOLVABLE_ARTIFACTS, "Cannot resolve g:missing:1");
            }
            return new AnalysisInput(List.of(), List.of());
        };
        final Workspace workspace = workspace(app("broken", "1", "g:missing"), app("order", "1", "g:a"));

        final WorkspaceResult result = handler(workspace, new RenderingFixture())
            .execute(new RunWorkspaceCommand(FILE, null, null, progress));

        assertThat(result.successful()).isFalse();
        assertThat(result.applications()).extracting(ApplicationResult::outcome)
            .containsExactly(ApplicationOutcome.FAILED, ApplicationOutcome.SUCCESSFUL);
        assertThat(result.applications().getFirst().failure()).satisfies(failure -> {
            assertThat(failure.stage()).isEqualTo(FailureStage.RESOLUTION);
            assertThat(failure.message()).contains("g:missing:1");
        });
        assertThat(pages).singleElement();
    }

    @Test
    @DisplayName("reports a missing configuration and error findings per application")
    void shouldReportConfigurationAndFindings() {
        final Workspace workspace = workspace(app("broken", "1", "g:a"), app("order", "1", "g:b"));

        withErrorFinding = true;

        final WorkspaceResult result = handler(workspace, new RenderingFixture())
            .execute(new RunWorkspaceCommand(FILE, null, null, progress));

        assertThat(result.applications()).extracting(r -> r.failure().stage())
            .containsExactly(FailureStage.CONFIGURATION, FailureStage.FINDINGS);
        assertThat(result.applications().get(0).failure().message()).contains("no configuration");
        assertThat(result.applications().get(1).failure().message()).isEqualTo("1 error finding(s); see report.md");
        assertThat(result.applications().get(1).report()).isEqualTo(ROOT.resolve("out/order/report.md"));
    }

    @Test
    @DisplayName("goes through every application when all fail, and still writes the entry page")
    void shouldContinueWhenAllApplicationsFail() {
        resolution = (analysis, classpath, repository) -> {
            throw new DddlensException(DddlensException.UNRESOLVABLE_ARTIFACTS, "Cannot resolve " + analysis);
        };

        final WorkspaceResult result = handler(workspace(app("order", "1", "g:a"), app("billing", "1", "g:b")),
            new RenderingFixture()).execute(new RunWorkspaceCommand(FILE, null, null, progress));

        assertThat(result.successful()).isFalse();
        assertThat(result.applications()).extracting(ApplicationResult::outcome)
            .containsExactly(ApplicationOutcome.FAILED, ApplicationOutcome.FAILED);
        assertThat(events).containsSubsequence("finish order FAILED", "finish billing FAILED");
        assertThat(outputs).isEmpty();
        assertThat(pages).singleElement().satisfies(page -> assertThat(page.applications())
            .isEqualTo(result.applications()));
    }

    @Test
    @DisplayName("counts an application with warnings only as documented")
    void shouldTreatWarningsAsSuccess() {
        withWarningFinding = true;

        final WorkspaceResult result = handler(workspace(app("order", "1", "g:a")), new RenderingFixture())
            .execute(new RunWorkspaceCommand(FILE, null, null, progress));

        assertThat(result.successful()).isTrue();
        assertThat(result.applications().getFirst()).satisfies(application -> {
            assertThat(application.outcome()).isEqualTo(ApplicationOutcome.WITH_FINDINGS);
            assertThat(application.failure()).isNull();
            assertThat(application.warningCount()).isEqualTo(1);
            assertThat(application.errorCount()).isZero();
        });
    }

    @Test
    @DisplayName("reports an unexpected failure while writing as a failure of the application")
    void shouldIsolateGenerationFailure() {
        resolution = (analysis, classpath, repository) -> {
            throw new IllegalStateException();
        };

        final WorkspaceResult result = handler(workspace(app("order", "1", "g:a")), new RenderingFixture())
            .execute(new RunWorkspaceCommand(FILE, null, null, null));

        assertThat(result.applications().getFirst().failure().message()).isEqualTo("IllegalStateException");
    }

    private RunWorkspaceHandler handler(final Workspace workspace, final RenderingFixture fixture) {
        final DddlensConfiguration configuration = RenderingFixture.configuration(false, false,
            new DddlensConfiguration.OutputConfig(null, null, null, null, null, null, null, null, false));
        final Map<TypeRef, TypeInfo> types = Map.of(ORDER, TypeInfo.of(ORDER, TypeKind.CLASS));
        final DocumentationService documentation = new DocumentationService(
            file -> {
                configurations.add(file);
                if (file.toString().contains("broken")) {
                    throw new DddlensException(DddlensException.INVALID_CONFIGURATION, "no configuration " + file);
                }
                return configuration;
            },
            input -> new TypeInventory(new TreeMap<>(types)),
            new ModelAssemblyService(List.of(errorSource())),
            new AdapterModelService((model, config, input) -> AdapterModel.empty(), (input, directory) -> List.of()),
            fixture.service(), (model, environment) -> new Document("report.md", ""),
            (model, environment) -> new Document("model.json", "{}"),
            (directory, diagrams, documents, obsoleteFiles, environment) -> {
                outputs.add(directory);
                return List.of(directory.resolve("index.html"), directory.resolve("report.md"));
            });
        return new RunWorkspaceHandler(new WorkspacePreparationService(file -> workspace,
            (build, timeout, log, lines) -> buildPort.run(build, timeout, log, lines),
            (analysis, classpath, repository) -> resolution.resolve(analysis, classpath, repository)),
            documentation, (directory, all, result) -> {
                pages.add(result);
                return directory.resolve("index.html");
            }, new SystemOverviewService(new SystemAssembler(List.of()), (system, settings) -> {
                system.participants().forEach(participant -> systemApplications.add(participant.name()));
                return List.of();
            }, (system, settings) -> settings.output().resolve("index.html"),
                (system, settings) -> settings.output().resolve("system.json")));
    }

    private RoleSourcePort errorSource() {
        return new RoleSourcePort() {
            @Override
            public RoleSourceKind kind() {
                return RoleSourceKind.YAML_CLASS;
            }

            @Override
            public RoleSourceResult contribute(final SourceContext context) {
                return new RoleSourceResult(List.of(), withErrorFinding ? List.of(RenderingFixture.error())
                    : withWarningFinding ? List.of(Finding.of(FindingCategory.ORPHAN_CONFIG_ENTRY, ORDER, "rule"))
                        : List.of());
            }
        };
    }

    private static Application built(final String name, final Duration timeout) {
        return new Application(name, "1", List.of(ArtifactCoordinate.parse("g:" + name)), null,
            ROOT.resolve(name + "/dddlens.yaml"), new OutputLocation(ROOT.resolve("out/" + name), false),
            new Build(ROOT.resolve(name + "-service"), "mvn install", timeout), false);
    }

    private static Workspace workspace(final Application... applications) {
        return new Workspace(FILE, List.of(applications));
    }

    private static Application app(final String name, final String version, final String analysed) {
        final List<ArtifactCoordinate> classpath = "order".equals(name) && "1.4.0".equals(version)
            ? List.of(ArtifactCoordinate.parse("g:order-adapter")) : List.of();
        return new Application(name, version, List.of(ArtifactCoordinate.parse(analysed)), classpath,
            ROOT.resolve(name + "/dddlens.yaml"), new OutputLocation(ROOT.resolve("out/" + name), false), null,
            false);
    }
}
