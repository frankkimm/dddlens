package de.kimmlingen.dddlens.application.exploration.service;

import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.comparison.port.out.WorkspaceRepositoryPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.QuickRunOutputs;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.ViewQuery;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.port.out.SourceFilePort;
import de.kimmlingen.dddlens.application.exploration.usecase.LoadViewHandler;
import de.kimmlingen.dddlens.application.exploration.usecase.OpenWorkspaceHandler;
import de.kimmlingen.dddlens.application.exploration.usecase.ReadSourceFileHandler;
import de.kimmlingen.dddlens.application.service.DiffFakes;
import de.kimmlingen.dddlens.application.workspace.port.out.RunRecordPort;
import de.kimmlingen.dddlens.domain.export.ExportedApplication;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.export.ExportedType;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.OutputLocation;
import de.kimmlingen.dddlens.domain.workspace.ProjectSource;
import de.kimmlingen.dddlens.domain.workspace.RunRecord;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("WorkspaceSnapshotService and the use cases of the views")
class WorkspaceSnapshotServiceTest {

    private static final Path ROOT = Path.of("ws").toAbsolutePath().normalize();
    private static final Path FILE = ROOT.resolve("dddlens-workspace.yaml");
    private static final String TYPE = "com.example.Order";

    private final Map<Path, String> contents = new HashMap<>();
    private final Map<Path, Instant> times = new HashMap<>();
    private final AtomicInteger loads = new AtomicInteger();

    private final TextFilePort files = new TextFilePort() {
        @Override
        public Optional<String> read(final Path file) {
            return Optional.ofNullable(contents.get(file));
        }

        @Override
        public Optional<Instant> modified(final Path file) {
            return Optional.ofNullable(times.get(file));
        }

        @Override
        public List<Path> write(final Path directory, final List<Document> documents) {
            return List.of();
        }
    };

    private final RunRecordPort records = new RunRecordPort() {
        @Override
        public List<RunRecord> read(final Path directory) {
            return List.of(new RunRecord("shop", true, null, null));
        }

        @Override
        public void write(final Path directory, final List<RunRecord> list) {
            // not written by the views
        }
    };

    private final WorkspaceSnapshotService snapshots = new WorkspaceSnapshotService(file -> {
        loads.incrementAndGet();
        final Application shop = new Application("shop", "1.0", List.of(), List.of(), ROOT.resolve("shop.yaml"),
            new OutputLocation(ROOT.resolve("out/shop"), true), null, false, null, null,
            new ProjectSource(ROOT.resolve("shop"), null, null, null));
        return new Workspace(file, List.of(shop));
    }, files, (json, label) -> new ExportedModel(label, 1, null, json, new ExportedApplication("com.example", null,
        null, null, null, false), List.of(new ExportedType(TYPE, "CLASS", List.of(), null, null, null)), null, null,
        null), (json, label) -> new ExportedSystem(label, 1, List.of(), List.of(), List.of()), records);

    private final SourceFilePort sources = (project, type) -> type.equals(TYPE)
        ? Optional.of(project.resolve("Order.java")) : Optional.empty();

    private final ViewAssemblyService views = new ViewAssemblyService(files, sources);

    @Test
    @DisplayName("opens a workspace, reads its outputs and reads them again only after a change")
    void shouldReadAgainAfterAChange() {
        assertThat(snapshots.current()).isEmpty();
        assertThat(snapshots.index()).isEmpty();
        final Path export = ROOT.resolve("out/shop/modell.json");
        contents.put(export, "de");
        times.put(export, Instant.parse("2026-11-20T08:00:00Z"));
        contents.put(ROOT.resolve("system.json"), "{}");

        final WorkspaceSnapshot opened = snapshots.open(FILE);

        assertThat(opened.application("shop").orElseThrow().model().language()).isEqualTo("de");
        assertThat(opened.application("shop").orElseThrow().exportFile()).isEqualTo(export);
        assertThat(opened.application("shop").orElseThrow().record().successful()).isTrue();
        assertThat(opened.withModel()).hasSize(1);
        assertThat(snapshots.current()).containsSame(opened);
        assertThat(loads).hasValue(1);

        contents.put(export, "en");
        times.put(export, Instant.parse("2026-11-20T09:00:00Z"));
        final WorkspaceSnapshot again = snapshots.current().orElseThrow();
        assertThat(again).isNotSameAs(opened);
        assertThat(again.application("shop").orElseThrow().model().language()).isEqualTo("en");
        assertThat(snapshots.index()).isPresent();
        assertThat(loads).hasValue(2);
    }

    @Test
    @DisplayName("shows a quick run only if it followed a change of the configuration after the full run")
    void shouldTakeTheQuickRunAfterACorrection() {
        final Path export = ROOT.resolve("out/shop/modell.json");
        contents.put(export, "de");
        times.put(export, Instant.parse("2026-11-20T08:00:00Z"));
        final Path quick = QuickRunOutputs.directory(FILE, "shop").resolve("modell.json");
        contents.put(quick, "en");
        times.put(quick, Instant.parse("2026-11-20T09:00:00Z"));
        times.put(ROOT.resolve("shop.yaml"), Instant.parse("2026-11-20T07:00:00Z"));

        final WorkspaceSnapshot unchanged = snapshots.open(FILE);
        assertThat(unchanged.application("shop").orElseThrow().quick()).isFalse();
        assertThat(unchanged.application("shop").orElseThrow().model().language()).isEqualTo("de");

        times.put(ROOT.resolve("shop.yaml"), Instant.parse("2026-11-20T08:30:00Z"));
        final WorkspaceSnapshot corrected = snapshots.current().orElseThrow();
        assertThat(corrected.application("shop").orElseThrow().quick()).isTrue();
        assertThat(corrected.application("shop").orElseThrow().model().language()).isEqualTo("en");

        times.put(ROOT.resolve("shop.yaml"), Instant.parse("2026-11-20T10:00:00Z"));
        final WorkspaceSnapshot reset = snapshots.current().orElseThrow();
        assertThat(reset.application("shop").orElseThrow().quick()).isFalse();
    }

    @Test
    @DisplayName("marks a configuration that differs from its last commit, also after a change, commit or reset"
        + " outside the views")
    void shouldMarkPendingChangesOfTheConfiguration() {
        final Path config = ROOT.resolve("shop.yaml");
        final Path state = ROOT.resolve(".git/index");
        final Map<String, String> committed = new HashMap<>(Map.of("shop.yaml", "rules: []\n"));
        final boolean[] withCommit = {true};
        final WorkspaceRepositoryPort repository = new WorkspaceRepositoryPort() {
            @Override
            public Optional<Path> locate(final Path directory) {
                return Optional.of(ROOT);
            }

            @Override
            public String resolve(final Path root, final String ref) {
                if (!withCommit[0]) {
                    throw new DddlensException(DddlensException.INVALID_INPUT, ref);
                }
                return "a".repeat(40);
            }

            @Override
            public Optional<Path> stateFile(final Path root) {
                return Optional.of(state);
            }

            @Override
            public Optional<String> fileAt(final Path root, final String commit, final String path) {
                return Optional.ofNullable(committed.get(path));
            }
        };
        final WorkspaceSnapshotService watched = watching(config, repository);
        contents.put(config, "rules: []\r\n");
        times.put(config, Instant.parse("2026-11-20T07:00:00Z"));
        times.put(state, Instant.parse("2026-11-20T07:00:00Z"));

        assertThat(watched.open(FILE).application("shop").orElseThrow().pending()).isFalse();

        contents.put(config, "rules: [x]\n");
        times.put(config, Instant.parse("2026-11-20T08:00:00Z"));
        assertThat(watched.current().orElseThrow().application("shop").orElseThrow().pending()).isTrue();
        assertThat(ViewAssemblyService.card(watched.current().orElseThrow().application("shop").orElseThrow())
            .pending()).isTrue();

        committed.put("shop.yaml", "rules: [x]\n");
        times.put(state, Instant.parse("2026-11-20T09:00:00Z"));
        assertThat(watched.current().orElseThrow().application("shop").orElseThrow().pending()).isFalse();

        withCommit[0] = false;
        times.put(state, Instant.parse("2026-11-20T10:00:00Z"));
        assertThat(watched.current().orElseThrow().application("shop").orElseThrow().pending()).isTrue();

        assertThat(watching(config, new NoRepository()).open(FILE).application("shop").orElseThrow().pending())
            .isFalse();
    }

    private WorkspaceSnapshotService watching(final Path config, final WorkspaceRepositoryPort repository) {
        return new WorkspaceSnapshotService(file -> new Workspace(file, List.of(new Application("shop", "1.0",
            List.of(), List.of(), config, new OutputLocation(ROOT.resolve("out/shop"), true), null, false, null, null,
            new ProjectSource(ROOT.resolve("shop"), null, null, null)))), files, (json, label) -> null,
            (json, label) -> null, records, repository);
    }

    @Test
    @DisplayName("loads views through the use case, also before a workspace is open")
    void shouldLoadViewsThroughTheUseCase() {
        final LoadViewHandler load = new LoadViewHandler(snapshots, views, new StateSnapshotService(snapshots,
            new NoRepository(), DiffFakes.service(new DiffFakes.Files())));
        assertThat(((View.Status) load.execute(new ViewQuery.Status())).open()).isFalse();
        assertThatThrownBy(() -> load.execute(new ViewQuery.System())).isInstanceOf(DddlensException.class)
            .extracting("code").isEqualTo(DddlensException.INVALID_WORKSPACE);

        final java.util.concurrent.atomic.AtomicInteger prepared = new java.util.concurrent.atomic.AtomicInteger();
        final View.Status opened = new OpenWorkspaceHandler(snapshots, views, prepared::incrementAndGet)
            .execute(FILE);

        assertThat(prepared).hasValue(1);
        assertThat(new OpenWorkspaceHandler(snapshots, views, () -> { }).execute(FILE).open()).isTrue();
        assertThat(opened.open()).isTrue();
        assertThat(opened.applications()).hasSize(1);
        assertThat(opened.applications().getFirst().hasModel()).isFalse();
        assertThat(((View.System) load.execute(new ViewQuery.System())).applications()).hasSize(1);
    }

    @Test
    @DisplayName("reads the source of a type from the project folder")
    void shouldReadTheSource() {
        final ReadSourceFileHandler read = new ReadSourceFileHandler(snapshots, sources, files);
        assertThatThrownBy(() -> read.execute("shop", TYPE)).isInstanceOf(DddlensException.class);
        contents.put(ROOT.resolve("out/shop/model.json"), "en");
        contents.put(ROOT.resolve("shop/Order.java"), "class Order {}");
        snapshots.open(FILE);

        assertThat(read.execute("shop", TYPE).text()).isEqualTo("class Order {}");
        assertThatThrownBy(() -> read.execute("shop", "com.example.Missing")).isInstanceOf(DddlensException.class);
        assertThatThrownBy(() -> read.execute("other", TYPE)).isInstanceOf(DddlensException.class);
    }

    /**
     * A workspace outside of any Git repository.
     */
    private static final class NoRepository implements WorkspaceRepositoryPort {

        @Override
        public Optional<Path> locate(final Path directory) {
            return Optional.empty();
        }

        @Override
        public String resolve(final Path repository, final String ref) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, ref);
        }

        @Override
        public Optional<String> fileAt(final Path repository, final String commit, final String path) {
            return Optional.empty();
        }
    }
}
