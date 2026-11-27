package de.kimmlingen.dddlens.application.usecase;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.port.in.ReadSourceFileUseCase;
import de.kimmlingen.dddlens.application.port.out.SourceFilePort;
import de.kimmlingen.dddlens.application.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.service.WorkspaceSnapshotService;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Reads the source file of a type from the project folder of its application.
 */
public class ReadSourceFileHandler implements ReadSourceFileUseCase {

    private final WorkspaceSnapshotService snapshots;
    private final SourceFilePort sources;
    private final TextFilePort files;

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
        final LoadedApplication loaded = snapshot.application(application).orElseThrow(() -> unknown(
            "application " + application));
        if (loaded.model() == null || loaded.model().type(type).isEmpty()) {
            throw unknown("type " + type + " of " + application);
        }
        final Path project = snapshot.workspace().projectDirectory(loaded.application())
            .orElseThrow(() -> unknown("project folder of " + application));
        final Path file = sources.locate(project, type).orElseThrow(() -> unknown("source of " + type));
        return new Source(file.toString(), files.read(file).orElseThrow(() -> unknown("source of " + type)));
    }

    private static DddlensException unknown(final String what) {
        return new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown " + what);
    }
}
