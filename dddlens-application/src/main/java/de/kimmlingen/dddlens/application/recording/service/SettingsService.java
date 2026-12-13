package de.kimmlingen.dddlens.application.recording.service;

import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.Ide;
import de.kimmlingen.dddlens.application.exploration.model.MachineSettings;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.port.out.MachineSettingsPort;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.application.recording.model.SettingsCommand;
import de.kimmlingen.dddlens.application.recording.port.out.WorkspaceEditPort;
import de.kimmlingen.dddlens.domain.deployment.DeploymentSettings;
import de.kimmlingen.dddlens.domain.recording.RecordingPolicy;
import de.kimmlingen.dddlens.domain.recording.RepositoryState;
import de.kimmlingen.dddlens.domain.workspace.UiSettings;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The settings of the web UI in the section {@code ui} of the workspace file: reading them with the state of the
 * repository and writing them as text.
 */
public class SettingsService {

    private final WorkspaceSnapshotService snapshots;
    private final WorkspaceEditPort edits;
    private final RecordingService recording;
    private final RecordingPolicy policy = new RecordingPolicy();
    private final MachineSettingsPort machine;

    /**
     * Creates the service.
     *
     * @param snapshots the open workspace
     * @param edits     changing the workspace file as text
     * @param recording the repository of the workspace
     * @param machine   the settings of this computer, for all workspaces
     */
    public SettingsService(final WorkspaceSnapshotService snapshots, final WorkspaceEditPort edits,
            final RecordingService recording, final MachineSettingsPort machine) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.edits = Objects.requireNonNull(edits, "edits");
        this.recording = Objects.requireNonNull(recording, "recording");
        this.machine = Objects.requireNonNull(machine, "machine");
    }

    /**
     * Returns the settings of the open workspace.
     *
     * @return the settings with the state of the repository
     */
    public View.Settings settings() {
        final WorkspaceSnapshot snapshot = snapshot();
        final EditableText text = edits.read(snapshot.workspace().file());
        return view(snapshot.workspace().ui(), snapshot.workspace().file(), snapshot.workspace().checkouts(),
            text.fingerprint(), building(snapshot.workspace().deployment()));
    }

    /**
     * Writes new settings into the workspace file while it has the content the user saw.
     *
     * @param command the settings
     * @return the settings now
     * @throws DddlensException with {@link DddlensException#FILE_CHANGED} if the file changed since
     */
    public View.Settings change(final SettingsCommand command) {
        MachineSettings programs = machine.read();
        final MachineSettings before = programs;
        if (command.graphvizDot() != null) {
            programs = programs.withGraphvizDot(program(command.graphvizDot()));
        }
        if (command.intellij() != null) {
            programs = programs.withProgram(Ide.INTELLIJ, program(command.intellij()));
        }
        if (command.vscode() != null) {
            programs = programs.withProgram(Ide.VSCODE, program(command.vscode()));
        }
        if (!programs.equals(before)) {
            machine.write(programs);
        }
        final Workspace workspace = snapshot().workspace();
        final Path file = workspace.file();
        final EditableText text = edits.read(file);
        final UiSettings settings = new UiSettings(command.recording(), command.quickRun(), command.commitMessage());
        String changed = edits.withUi(text, settings);
        Path shown = workspace.checkouts();
        if (command.checkouts() != null) {
            final String folder = checkouts(file, command.checkouts());
            changed = edits.withCheckouts(new EditableText(file, changed, text.fingerprint(), text.modified()),
                folder);
            final Path base = file.toAbsolutePath().normalize().getParent();
            shown = base.resolve(folder == null ? Workspace.DEFAULT_CHECKOUTS : Path.of(folder)).normalize();
        }
        Boolean building = building(workspace.deployment());
        if (command.buildDependencies() != null && building != null) {
            changed = edits.withBuildDependencies(new EditableText(file, changed, text.fingerprint(),
                text.modified()), command.buildDependencies());
            building = command.buildDependencies();
        }
        final EditableText written = edits.write(file, command.fingerprint() == null ? text.fingerprint()
            : command.fingerprint(), changed);
        return view(settings, file, shown, written.fingerprint(), building);
    }

    /** Whether runs fetch missing dependencies of charts; {@code null} without deliveries in the workspace. */
    private static Boolean building(final DeploymentSettings deployment) {
        return deployment.enabled() ? deployment.buildDependencies() : null;
    }

    /** A path of a program as it is kept: checked that it exists; empty to look for the program. */
    private static String program(final String path) {
        final String stripped = path.strip();
        if (!stripped.isEmpty() && !Files.isRegularFile(Path.of(stripped))) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "There is no file " + stripped);
        }
        return stripped;
    }

    /**
     * Tells whether a correction is followed by a quick run.
     *
     * @return the setting of the open workspace; {@code true} without one
     */
    public boolean quickRun() {
        return snapshots.current().map(snapshot -> snapshot.workspace().ui().quickRun()).orElse(true);
    }

    /**
     * The folder as it goes into the workspace file: inside the folder of the file relative with {@code /}, else
     * absolute; {@code null} for the default.
     */
    static String checkouts(final Path file, final String folder) {
        if (folder.isBlank()) {
            return null;
        }
        final Path base = file.toAbsolutePath().normalize().getParent();
        final Path chosen = base.resolve(folder.strip()).normalize();
        if (chosen.equals(base.resolve(Workspace.DEFAULT_CHECKOUTS).normalize())) {
            return null;
        }
        return chosen.startsWith(base) ? base.relativize(chosen).toString().replace('\\', '/')
            : chosen.toString().replace('\\', '/');
    }

    private View.Settings view(final UiSettings settings, final Path file, final Path checkouts,
            final String fingerprint, final Boolean buildDependencies) {
        final Optional<RecordingService.Repository> repository = recording.repository();
        final RepositoryState state = repository.map(RecordingService.Repository::state)
            .orElse(RepositoryState.NONE);
        final RecordingPolicy.Reason blocked = policy.decide(state, true, List.of("any"));
        return new View.Settings(settings.recording(), settings.quickRun(), settings.commitMessage(),
            repository.map(found -> found.root().toString()).orElse(null), state.branch(),
            blocked == null ? null : blocked.name(), file.toString(), fingerprint, checkouts.toString(),
            !checkouts.equals(file.toAbsolutePath().normalize().getParent()
                .resolve(Workspace.DEFAULT_CHECKOUTS).normalize()), machine.read().graphvizDot(),
            machine.graphvizDot().map(Path::toString).orElse(null), machine.location().toString(),
            machine.read().intellij(), machine.program(Ide.INTELLIJ).map(Path::toString).orElse(null),
            machine.read().vscode(), machine.program(Ide.VSCODE).map(Path::toString).orElse(null),
            buildDependencies);
    }

    private WorkspaceSnapshot snapshot() {
        return snapshots.current().orElseThrow(() -> new DddlensException(DddlensException.INVALID_WORKSPACE,
            "No workspace is open"));
    }
}
