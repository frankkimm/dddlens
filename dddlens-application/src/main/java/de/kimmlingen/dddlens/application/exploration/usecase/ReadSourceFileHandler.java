package de.kimmlingen.dddlens.application.exploration.usecase;

import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.exploration.port.in.ReadSourceFileUseCase;
import de.kimmlingen.dddlens.application.exploration.port.out.SourceFilePort;
import de.kimmlingen.dddlens.application.exploration.service.SourceLocationService;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads the source file of a type from the project folder of its application, or of a component or service from
 * the folder of its frontend.
 */
public class ReadSourceFileHandler implements ReadSourceFileUseCase {

    private final WorkspaceSnapshotService snapshots;
    private final SourceFilePort sources;
    private final TextFilePort files;
    private final SourceLocationService frontends = new SourceLocationService();

    /**
     * Creates the handler.
     *
     * @param snapshots the open workspace
     * @param sources   finding the source file
     * @param files     reading it
     */
    public ReadSourceFileHandler(final WorkspaceSnapshotService snapshots, final SourceFilePort sources,
            final TextFilePort files) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.sources = Objects.requireNonNull(sources, "sources");
        this.files = Objects.requireNonNull(files, "files");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Source execute(final String application, final String type) {
        final WorkspaceSnapshot snapshot = snapshots.current().orElseThrow(() -> new DddlensException(
            DddlensException.INVALID_WORKSPACE, "No workspace is open"));
        if (snapshot.application(application).isEmpty() && frontends.isFrontend(snapshot, application)) {
            final SourceLocationService.Located located = frontends.locate(snapshot, application, type)
                .orElseThrow(() -> unknown("source of " + type + " of " + application));
            final String text = files.read(located.file()).orElseThrow(() -> unknown("source of " + type));
            return new Source(located.file().toString(), text,
                SourceLocationService.declarationLine(text, type, located.line()));
        }
        final LoadedApplication loaded = snapshot.application(application).orElseThrow(() -> unknown(
            "application " + application));
        if (loaded.model() == null || loaded.model().type(type).isEmpty()) {
            throw unknown("type " + type + " of " + application);
        }
        final List<Path> folders = snapshot.workspace().sourceDirectories(loaded.application());
        if (folders.isEmpty()) {
            throw unknown("project folder of " + application);
        }
        final Path file = folders.stream().map(folder -> sources.locate(folder, type)).flatMap(Optional::stream)
            .findFirst().orElseThrow(() -> unknown("source of " + type));
        final String text = files.read(file).orElseThrow(() -> unknown("source of " + type));
        return new Source(file.toString(), text, SourceLocationService.declarationLine(text, type));
    }

    private static DddlensException unknown(final String what) {
        return new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown " + what);
    }
}
