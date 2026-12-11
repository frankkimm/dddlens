package de.kimmlingen.dddlens.application.service;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.BasisKind;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceReport;
import de.kimmlingen.dddlens.application.workspace.model.BuildRun;
import de.kimmlingen.dddlens.application.workspace.model.CheckedOutRepository;
import de.kimmlingen.dddlens.application.workspace.model.CompiledSources;
import de.kimmlingen.dddlens.application.workspace.model.ProjectModule;
import de.kimmlingen.dddlens.application.workspace.model.ProjectStructure;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.out.RepositoryCheckoutPort;
import de.kimmlingen.dddlens.application.workspace.port.out.SourceCompilationPort;
import de.kimmlingen.dddlens.application.workspace.service.ProjectInputService;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.Build;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import de.kimmlingen.dddlens.domain.workspace.OutputLocation;
import de.kimmlingen.dddlens.domain.workspace.ProjectSource;
import de.kimmlingen.dddlens.domain.workspace.RepositorySource;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Preparing an application from its project")
class ProjectPreparationTest {

    private static final String HASH = "500158f732419217507c7656904b8e6aa1bcc0d6";

    @TempDir
    private Path root;

    private final List<String> calls = new ArrayList<>();

    private ProjectModule domain;
    private ProjectModule application;
    private ProjectModule parent;

    private final AtomicReference<Path> compiledInto = new AtomicReference<>();

    private SourceCompilationPort compilation = (analysed, supporting, classpath, target) -> {
        calls.add("compile " + names(analysed) + " supporting " + names(supporting) + " cp " + classpath.size());
        compiledInto.set(target);
        final List<Path> directories = analysed.stream()
            .map(module -> target.resolve(module.coordinate().artifactId()).resolve("target/classes")).toList();
        return new CompiledSources(directories, new SourceReport(3, null, null, null, null, null));
    };

    private RepositoryCheckoutPort checkout = (source, checkouts, fetch, timeout) -> {
        calls.add("checkout " + source.requested() + " fetch " + fetch);
        return new CheckedOutRepository(source, checkouts.resolve(source.checkoutPath()), HASH, fetch);
    };

    @BeforeEach
    void createModules() {
        domain = module("shop-domain");
        application = module("shop-app");
        parent = new ProjectModule(ArtifactCoordinate.parse("com.example:shop:1.0"), root, List.of(), null,
            root.resolve("target/classes"), null, null, "pom");
    }

    @Test
    @DisplayName("takes the compiled classes of the project when every analysed module has them")
    void shouldUseClassesOfProject() throws IOException {
        classes(domain);
        classes(application);

        final var prepared = service().prepare(app(List.of(), project(null), build()), null, RunOptions.DEFAULT,
            WorkspacePreparationService.PreparationProgress.NONE);

        assertThat(prepared.failed()).isFalse();
        assertThat(prepared.input().analysisEntries()).containsExactly(domain.outputDirectory(),
            application.outputDirectory());
        assertThat(prepared.input().basis().kind()).isEqualTo(BasisKind.CLASSES_PROJECT);
        assertThat(prepared.input().provenance().applicationVersion()).isEqualTo("1.0");
        assertThat(prepared.release()).isNull();
        assertThat(calls).containsExactly("build", "structure");
    }

    @Test
    @DisplayName("compiles the sources when a module has no classes, with the others as supporting modules")
    void shouldCompileSourcesWhenClassesAreMissing() throws IOException {
        classes(domain);

        final var prepared = service().prepare(app(List.of(c("shop-app")), project(null), null), null,
            RunOptions.DEFAULT, WorkspacePreparationService.PreparationProgress.NONE);

        assertThat(prepared.input().basis().kind()).isEqualTo(BasisKind.SOURCES);
        assertThat(prepared.input().basis().reason()).isEqualTo("module shop-app has no compiled classes");
        assertThat(prepared.input().basis().sources().unresolvedDependencies()).containsExactly("g:missing:1");
        assertThat(prepared.input().classpath()).contains(domain.outputDirectory());
        assertThat(calls).contains("compile [shop-app] supporting [shop-domain] cp 1");
        assertThat(prepared.input().analysisEntries().getFirst()).startsWithRaw(compiledInto.get());
        prepared.close();
        assertThat(compiledInto.get()).exists();
    }

    @Test
    @DisplayName("compiles the same sources once and again only after they changed; the old folder goes with its last reader")
    void shouldCompileSameSourcesOnce() throws IOException {
        classes(domain);
        final WorkspacePreparationService service = service();
        final Application app = app(List.of(c("shop-app")), project(null), null);
        final Path source = application.sourceRoots().getFirst().resolve("Shop.java");
        Files.createDirectories(source.getParent());
        Files.writeString(source, "class Shop {}");

        final var first = service.prepare(app, RunOptions.DEFAULT, WorkspacePreparationService.PreparationProgress.NONE);
        final Path folder = compiledInto.get();
        first.close();
        first.close();
        try (var again = service.prepare(app, RunOptions.DEFAULT,
                WorkspacePreparationService.PreparationProgress.NONE)) {
            assertThat(calls.stream().filter(call -> call.startsWith("compile"))).hasSize(1);
            assertThat(again.input().analysisEntries().getFirst()).startsWithRaw(folder);

            Files.writeString(source, "class Shop { int changed; }");
            try (var changed = service.prepare(app, RunOptions.DEFAULT,
                    WorkspacePreparationService.PreparationProgress.NONE)) {
                assertThat(calls.stream().filter(call -> call.startsWith("compile"))).hasSize(2);
                assertThat(compiledInto.get()).isNotEqualTo(folder);
                assertThat(folder).as("still read by the preparation before").exists();
            }
        }
        assertThat(folder).as("replaced and released").doesNotExist();
        assertThat(compiledInto.get()).exists();
    }

    @Test
    @DisplayName("compiles the sources and runs no build when sources are requested")
    void shouldCompileSourcesOnRequest() throws IOException {
        classes(domain);
        classes(application);

        try (var prepared = service().prepare(app(List.of(), project(SourceSelection.SOURCES), build()), null,
                RunOptions.DEFAULT, WorkspacePreparationService.PreparationProgress.NONE)) {
            assertThat(prepared.input().basis().reason()).isEqualTo("sources requested");
            assertThat(prepared.build()).isNull();
            assertThat(calls).doesNotContain("build");
        }
    }

    @Test
    @DisplayName("lets the options override the choice of the workspace file")
    void shouldLetOptionsOverrideSelection() throws IOException {
        classes(domain);
        classes(application);
        final RunOptions sources = new RunOptions(false, false, null, null, SourceSelection.SOURCES, null, true);

        try (var prepared = service().prepare(app(List.of(), project(SourceSelection.CLASSES), null), null,
                sources, WorkspacePreparationService.PreparationProgress.NONE)) {
            assertThat(prepared.input().basis().kind()).isEqualTo(BasisKind.SOURCES);
        }
    }

    @Test
    @DisplayName("fails in the compilation stage when classes are requested but missing")
    void shouldFailWhenClassesAreMissing() {
        final var prepared = service().prepare(app(List.of(), project(SourceSelection.CLASSES), null), null,
            RunOptions.DEFAULT, WorkspacePreparationService.PreparationProgress.NONE);

        assertThat(prepared.failure().stage()).isEqualTo(FailureStage.COMPILATION);
        assertThat(prepared.failure().message()).contains(DddlensException.CLASSES_MISSING, "shop-domain");
    }

    @Test
    @DisplayName("fails in the resolution stage for an artifact that is no module and for a project without module")
    void shouldFailForUnknownModules() {
        final var unknown = service().prepare(app(List.of(c("other")), project(null), null), null,
            RunOptions.DEFAULT, WorkspacePreparationService.PreparationProgress.NONE);
        assertThat(unknown.failure().stage()).isEqualTo(FailureStage.RESOLUTION);
        assertThat(unknown.failure().message()).contains("com.example:other", "no module");

        domain = parent;
        application = parent;
        final var empty = service().prepare(app(List.of(), project(null), null), null, RunOptions.DEFAULT,
            WorkspacePreparationService.PreparationProgress.NONE);
        assertThat(empty.failure().message()).contains("no module with sources");
    }

    @Test
    @DisplayName("removes the temporary folder and fails in the compilation stage when compiling breaks")
    void shouldCleanUpWhenCompilingBreaks() {
        compilation = (analysed, supporting, classpath, target) -> {
            compiledInto.set(target);
            throw new DddlensException(DddlensException.COMPILATION_FAILED, "no log");
        };

        final var prepared = service().prepare(app(List.of(), project(null), null), null, RunOptions.DEFAULT,
            WorkspacePreparationService.PreparationProgress.NONE);

        assertThat(prepared.failure().stage()).isEqualTo(FailureStage.COMPILATION);
        assertThat(compiledInto.get()).doesNotExist();
    }

    @Test
    @DisplayName("resolves further artifacts of the workspace file onto the class path")
    void shouldResolveFurtherArtifacts() throws IOException {
        classes(domain);
        classes(application);
        final Application withClasspath = new Application("shop", null, List.of(), List.of(c("extra:2")),
            root.resolve("dddlens.yaml"), new OutputLocation(root.resolve("out"), true), null, false, null, null,
            project(null));

        final var prepared = service().prepare(withClasspath, null, RunOptions.DEFAULT,
            WorkspacePreparationService.PreparationProgress.NONE);

        assertThat(prepared.input().classpath()).contains(root.resolve("extra.jar"));
    }

    @Test
    @DisplayName("fetches the repository first and reads the project in its copy")
    void shouldFetchRepository() throws IOException {
        final Path checkouts = root.resolve("copies");
        final RepositorySource source = new RepositorySource("https://github.com/acme/shop", HASH, null);
        domain = module("shop-domain", checkouts.resolve("github.com/acme/shop"));
        application = module("shop-app", checkouts.resolve("github.com/acme/shop"));
        final List<String> events = new ArrayList<>();
        final var progress = new WorkspacePreparationService.PreparationProgress() {
            @Override
            public void fetching(final String name) {
                events.add("fetching " + name);
            }
        };

        try (var prepared = service().prepare(app(List.of(), new ProjectSource(null, source, null, null), null),
                checkouts, new RunOptions(false, false, null, null, null, null, false), progress)) {
            assertThat(prepared.input().basis().repository().commit()).isEqualTo(HASH);
            assertThat(prepared.input().basis().repository().url()).isEqualTo("https://github.com/acme/shop");
            assertThat(calls.getFirst()).isEqualTo("checkout " + HASH + " fetch false");
            assertThat(calls).contains("structure " + checkouts.resolve("github.com/acme/shop"));
            assertThat(events).containsExactly("fetching shop");
        }
    }

    @Test
    @DisplayName("fails in the fetch stage when the repository cannot be fetched or no checkout is possible")
    void shouldFailToFetch() {
        final RepositorySource source = new RepositorySource("https://github.com/acme/shop", HASH, null);
        final Application fetched = app(List.of(), new ProjectSource(null, source, null, null), null);
        checkout = (s, checkouts, fetch, timeout) -> {
            throw new DddlensException(DddlensException.FETCH_FAILED, "unknown commit");
        };

        assertThat(service().prepare(fetched, root, RunOptions.DEFAULT,
            WorkspacePreparationService.PreparationProgress.NONE).failure().stage()).isEqualTo(FailureStage.FETCH);
        assertThat(service().prepare(fetched, RunOptions.DEFAULT,
            WorkspacePreparationService.PreparationProgress.NONE).failure().message())
            .contains("cannot be fetched in this run");
        assertThat(new WorkspacePreparationService(file -> new Workspace(root.resolve("w.yaml"), List.of(fetched)),
            (build, timeout, log, lines) -> null, (analysis, classpath, repository) -> null)
            .prepare(app(List.of(), project(null), null), RunOptions.DEFAULT,
                WorkspacePreparationService.PreparationProgress.NONE).failure().message())
            .contains("cannot be read in this run");
    }

    private WorkspacePreparationService service() {
        final ProjectInputService input = new ProjectInputService((directory, repository) -> {
            calls.add(calls.isEmpty() || !calls.getLast().startsWith("checkout") ? "structure"
                : "structure " + directory);
            return new ProjectStructure(directory, List.of(parent, domain, application), List.of(root.resolve("a.jar")),
                List.of("g:missing:1"));
        }, (analysed, supporting, classpath, target) -> compilation.compile(analysed, supporting, classpath, target),
            (analysis, classpath, repository) -> new AnalysisInput(List.of(), List.of(root.resolve("extra.jar"))));
        return new WorkspacePreparationService(file -> null, (build, timeout, log, lines) -> {
            calls.add("build");
            return new BuildRun(0, false, Duration.ofSeconds(1), log, List.of());
        }, (analysis, classpath, repository) -> new AnalysisInput(List.of(), List.of()), input,
            (source, checkouts, fetch, timeout) -> checkout.checkout(source, checkouts, fetch, timeout));
    }

    private Application app(final List<ArtifactCoordinate> analysis, final ProjectSource project,
            final Build build) {
        return new Application("shop", null, analysis, null, root.resolve("dddlens.yaml"),
            new OutputLocation(root.resolve("out"), true), build, false, null, null, project);
    }

    private ProjectSource project(final SourceSelection selection) {
        return new ProjectSource(root, null, null, selection);
    }

    private Build build() {
        return new Build(root, "mvn install", null);
    }

    private ProjectModule module(final String artifact) {
        return module(artifact, root);
    }

    private static ProjectModule module(final String artifact, final Path base) {
        final Path directory = base.resolve(artifact);
        return new ProjectModule(ArtifactCoordinate.parse("com.example:" + artifact + ":1.0"), directory,
            List.of(directory.resolve("src/main/java")), null, directory.resolve("target/classes"), null, null, "jar");
    }

    private static void classes(final ProjectModule module) throws IOException {
        Files.createDirectories(module.outputDirectory());
        Files.writeString(module.outputDirectory().resolve("A.class"), "");
    }

    private static ArtifactCoordinate c(final String artifact) {
        return ArtifactCoordinate.parse("com.example:" + artifact);
    }

    private static List<String> names(final List<ProjectModule> modules) {
        return modules.stream().map(module -> module.coordinate().artifactId()).toList();
    }
}
