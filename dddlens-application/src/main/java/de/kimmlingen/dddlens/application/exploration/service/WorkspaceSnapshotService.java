package de.kimmlingen.dddlens.application.exploration.service;

import de.kimmlingen.dddlens.application.comparison.port.out.ModelExportReaderPort;
import de.kimmlingen.dddlens.application.comparison.port.out.SystemExportReaderPort;
import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.comparison.port.out.WorkspaceRepositoryPort;
import de.kimmlingen.dddlens.application.comparison.service.DiffService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.QuickRunOutputs;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceIndex;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.workspace.port.out.RunRecordPort;
import de.kimmlingen.dddlens.application.workspace.port.out.WorkspacePort;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.RunRecord;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Keeps the open workspace of the web UI and its outputs in memory: reads the workspace file, the model exports, the
 * system overview and the records of the runs, and reads them again as soon as one of these files has changed, e.g.
 * after a run from the command line.
 */
public class WorkspaceSnapshotService {

    private final WorkspacePort workspaces;
    private final TextFilePort files;
    private final ModelExportReaderPort models;
    private final SystemExportReaderPort systems;
    private final RunRecordPort records;
    private final WorkspaceRepositoryPort repositories;

    private Path file;
    private Loaded loaded;

    /**
     * Creates the service without an open workspace.
     *
     * @param workspaces reading of workspace files
     * @param files      reading of the output files
     * @param models     reading of model exports
     * @param systems    reading of the system overview
     * @param records    reading of the records of the runs
     */
    public WorkspaceSnapshotService(final WorkspacePort workspaces, final TextFilePort files,
            final ModelExportReaderPort models, final SystemExportReaderPort systems, final RunRecordPort records) {
        this(workspaces, files, models, systems, records, null);
    }

    /**
     * Creates the service without an open workspace that also tells which configurations differ from the last
     * commit of their repository.
     *
     * @param workspaces   reading of workspace files
     * @param files        reading of the output files
     * @param models       reading of model exports
     * @param systems      reading of the system overview
     * @param records      reading of the records of the runs
     * @param repositories reading of the repositories the configurations lie in; {@code null} to not check them
     */
    public WorkspaceSnapshotService(final WorkspacePort workspaces, final TextFilePort files,
            final ModelExportReaderPort models, final SystemExportReaderPort systems, final RunRecordPort records,
            final WorkspaceRepositoryPort repositories) {
        this.workspaces = Objects.requireNonNull(workspaces, "workspaces");
        this.files = Objects.requireNonNull(files, "files");
        this.models = Objects.requireNonNull(models, "models");
        this.systems = Objects.requireNonNull(systems, "systems");
        this.records = Objects.requireNonNull(records, "records");
        this.repositories = repositories;
    }

    /**
     * Opens a workspace; it stays open until another one is opened.
     *
     * @param workspaceFile the workspace file
     * @return the snapshot
     * @throws DddlensException with {@link DddlensException#INVALID_WORKSPACE} if the file is missing or invalid
     */
    public synchronized WorkspaceSnapshot open(final Path workspaceFile) {
        final Loaded opened = load(workspaceFile.toAbsolutePath().normalize());
        this.file = opened.snapshot().workspace().file();
        this.loaded = opened;
        return opened.snapshot();
    }

    /**
     * Returns the open workspace, read again if one of its files has changed.
     *
     * @return the snapshot, empty if no workspace is open
     */
    public synchronized Optional<WorkspaceSnapshot> current() {
        return currentLoaded().map(Loaded::snapshot);
    }

    /**
     * Returns the index of the open workspace.
     *
     * @return the index, empty if no workspace is open
     */
    public synchronized Optional<WorkspaceIndex> index() {
        return currentLoaded().map(Loaded::index);
    }

    private Optional<Loaded> currentLoaded() {
        if (file == null) {
            return Optional.empty();
        }
        if (changed(loaded.snapshot())) {
            loaded = load(file);
        }
        return Optional.of(loaded);
    }

    private boolean changed(final WorkspaceSnapshot snapshot) {
        return snapshot.stamps().entrySet().stream().anyMatch(stamp -> !stamp.getValue().equals(
            files.modified(stamp.getKey()).orElse(Instant.EPOCH)));
    }

    private Loaded load(final Path workspaceFile) {
        final Workspace workspace = workspaces.load(workspaceFile);
        final Map<Path, Instant> stamps = new HashMap<>();
        stamp(stamps, workspace.file());
        final Map<String, RunRecord> byName = new HashMap<>();
        records.read(workspace.directory()).forEach(record -> byName.put(record.application(), record));
        stamp(stamps, workspace.directory().resolve(RunRecordPort.FILE_NAME));
        final Map<String, LoadedApplication> applications = new LinkedHashMap<>();
        for (final Application application : workspace.applications()) {
            applications.put(application.name(), quicker(loadApplication(application, byName.get(application.name()),
                stamps), QuickRunOutputs.directory(workspace.file(), application.name()), stamps)
                .withPending(pending(application.configFile(), stamps)));
        }
        final Path systemFile = workspace.system().output().resolve(DiffService.SYSTEM_FILE);
        stamp(stamps, systemFile);
        final ExportedSystem system = files.read(systemFile).map(json -> systems.read(json, systemFile.toString()))
            .orElse(null);
        final WorkspaceSnapshot snapshot = new WorkspaceSnapshot(workspace, applications, system, stamps,
            records.readSystem(workspace.directory()).orElse(null));
        return new Loaded(snapshot, WorkspaceIndex.of(snapshot));
    }

    /**
     * Takes the export of a quick run instead of the one of the last full run if the configuration changed after the
     * full run and the quick run followed that change; a configuration changed again afterwards, e.g. reset in Git,
     * shows the full run.
     */
    private LoadedApplication quicker(final LoadedApplication full, final Path quickDirectory,
            final Map<Path, Instant> stamps) {
        final LoadedApplication quick = loadApplication(full.application(), full.record(), stamps, quickDirectory);
        if (quick.model() == null || quick.exported() == null
            || full.exported() != null && !quick.exported().isAfter(full.exported())) {
            return full;
        }
        final Path config = full.application().configFile();
        if (full.exported() != null && config != null) {
            stamp(stamps, config);
            final Instant changed = files.modified(config).orElse(Instant.EPOCH);
            if (!changed.isAfter(full.exported()) || changed.isAfter(quick.exported())) {
                return full;
            }
        }
        return new LoadedApplication(full.application(), quick.model(), quick.exportFile(), quick.exported(),
            full.record(), true);
    }

    /**
     * Tells whether a configuration differs from the last commit of the repository it lies in, wherever it was
     * changed. The file and the state of its repository are watched, so that a change, a commit or a reset shows at
     * the next look.
     */
    private boolean pending(final Path config, final Map<Path, Instant> stamps) {
        if (repositories == null || config == null) {
            return false;
        }
        stamp(stamps, config);
        try {
            final Path directory = config.toAbsolutePath().normalize().getParent();
            final Optional<Path> repository = directory == null ? Optional.empty() : repositories.locate(directory);
            if (repository.isEmpty()) {
                return false;
            }
            repositories.stateFile(repository.get()).ifPresent(state -> stamp(stamps, state));
            final String current = files.read(config).orElse("");
            final String relative = repository.get().toAbsolutePath().normalize()
                .relativize(config.toAbsolutePath().normalize()).toString().replace('\\', '/');
            String committed;
            try {
                committed = repositories.fileAt(repository.get(), repositories.resolve(repository.get(), "HEAD"),
                    relative).orElse("");
            } catch (final DddlensException noCommit) {
                committed = "";
            }
            return !current.lines().toList().equals(committed.lines().toList());
        } catch (final DddlensException noVersionControl) {
            return false;
        }
    }

    private LoadedApplication loadApplication(final Application application, final RunRecord record,
            final Map<Path, Instant> stamps) {
        return loadApplication(application, record, stamps, application.output().directory());
    }

    private LoadedApplication loadApplication(final Application application, final RunRecord record,
            final Map<Path, Instant> stamps, final Path directory) {
        for (final String name : DiffService.EXPORT_FILES) {
            final Path export = directory.resolve(name);
            stamp(stamps, export);
            final Optional<String> json = files.read(export);
            if (json.isPresent()) {
                final ExportedModel model = models.read(json.get(), application.name());
                return new LoadedApplication(application, model, export, files.modified(export).orElse(null),
                    record);
            }
        }
        return new LoadedApplication(application, null, null, null, record);
    }

    private void stamp(final Map<Path, Instant> stamps, final Path path) {
        stamps.put(path, files.modified(path).orElse(Instant.EPOCH));
    }

    /**
     * A read workspace with its index.
     *
     * @param snapshot the outputs
     * @param index    the index over them
     */
    private record Loaded(WorkspaceSnapshot snapshot, WorkspaceIndex index) {
    }
}
