package de.kimmlingen.dddlens.application.exploration.usecase;

import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.exploration.port.in.OpenInIdeUseCase;
import de.kimmlingen.dddlens.application.exploration.port.out.IdeLauncherPort;
import de.kimmlingen.dddlens.application.exploration.port.out.MachineSettingsPort;
import de.kimmlingen.dddlens.application.exploration.port.out.SourceFilePort;
import de.kimmlingen.dddlens.application.exploration.service.DeploymentSourceLocator;
import de.kimmlingen.dddlens.application.exploration.service.SourceLocationService;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Opens the source file of a type in a development environment at the line of its declaration: finds the file in
 * the project folder of the application (for a component or service of a frontend in the folder of the frontend),
 * the line in the file and the program on this computer, then starts it.
 */
public class OpenInIdeHandler implements OpenInIdeUseCase {

    private final WorkspaceSnapshotService snapshots;
    private final SourceFilePort sources;
    private final TextFilePort files;
    private final MachineSettingsPort machine;
    private final IdeLauncherPort launcher;
    private final SourceLocationService locations = new SourceLocationService();
    private final DeploymentSourceLocator copies;

    /**
     * Creates the handler.
     *
     * @param snapshots the open workspace
     * @param sources   finding the source file
     * @param files     reading it
     * @param machine   the programs of this computer
     * @param launcher  starting a program
     * @param copies    finding a file in a copy of the deliveries; {@code null} without
     */
    public OpenInIdeHandler(final WorkspaceSnapshotService snapshots, final SourceFilePort sources,
            final TextFilePort files, final MachineSettingsPort machine, final IdeLauncherPort launcher,
            final DeploymentSourceLocator copies) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.sources = Objects.requireNonNull(sources, "sources");
        this.files = Objects.requireNonNull(files, "files");
        this.machine = Objects.requireNonNull(machine, "machine");
        this.launcher = Objects.requireNonNull(launcher, "launcher");
        this.copies = copies;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Result execute(final Command command) {
        final WorkspaceSnapshot snapshot = snapshots.current().orElseThrow(() -> new DddlensException(
            DddlensException.INVALID_WORKSPACE, "No workspace is open"));
        final Path file;
        final int line;
        if (command.file() != null) {
            if (copies == null) {
                throw unknown("file " + command.file().path());
            }
            file = copies.locate(snapshot, command.file().repository(), command.file().ref(), command.file()
                .path()).file();
            line = Math.max(1, command.file().line());
        } else if (snapshot.application(command.application()).isEmpty()
            && locations.isFrontend(snapshot, command.application())) {
            final SourceLocationService.Located located = locations.locate(snapshot, command.application(),
                command.type()).orElseThrow(() -> unknown("source of " + command.type() + " of "
                    + command.application()));
            file = located.file();
            line = files.read(file).map(text -> SourceLocationService.declarationLine(text, command.type(),
                located.line())).orElse(located.line());
        } else {
            final LoadedApplication loaded = snapshot.application(command.application()).orElseThrow(() -> unknown(
                "application " + command.application()));
            if (loaded.model() == null || loaded.model().type(command.type()).isEmpty()) {
                throw unknown("type " + command.type() + " of " + command.application());
            }
            final List<Path> folders = snapshot.workspace().sourceDirectories(loaded.application());
            if (folders.isEmpty()) {
                throw unknown("project folder of " + command.application());
            }
            file = folders.stream().map(folder -> sources.locate(folder, command.type())).flatMap(Optional::stream)
                .findFirst().orElseThrow(() -> unknown("source of " + command.type()));
            line = files.read(file).map(text -> declarationLine(text, command.type())).orElse(1);
        }
        final Optional<Path> program = machine.program(command.ide());
        if (program.isEmpty()) {
            return new Result(false, null, file.toString(), line);
        }
        launcher.open(program.get(), command.ide(), file, line);
        return new Result(true, program.get().toString(), file.toString(), line);
    }

    /**
     * Finds the line that declares a type: the first line with {@code class}, {@code interface}, {@code enum},
     * {@code record} or {@code @interface} followed by its simple name, outside of comments that begin a line.
     *
     * @param text the source file
     * @param type the binary or qualified name of the type, e.g. {@code com.example.Order$Line}
     * @return the line, from 1; 1 if there is none
     */
    static int declarationLine(final String text, final String type) {
        return SourceLocationService.declarationLine(text, type);
    }

    private static DddlensException unknown(final String what) {
        return new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown " + what);
    }
}
