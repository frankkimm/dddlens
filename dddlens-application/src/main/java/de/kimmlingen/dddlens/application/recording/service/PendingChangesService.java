package de.kimmlingen.dddlens.application.recording.service;

import de.kimmlingen.dddlens.application.comparison.port.out.WorkspaceRepositoryPort;
import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.correction.port.out.ConfigurationEditPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.CorrectionResult;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.RecordResult;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.application.recording.port.out.RecordingPort;
import de.kimmlingen.dddlens.domain.recording.RecordingPolicy;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Changes of the configurations that are not committed yet: the difference of a configuration file to the last
 * commit of the repository it lies in, and discarding it.
 */
public class PendingChangesService {

    private final WorkspaceSnapshotService snapshots;
    private final WorkspaceRepositoryPort repositories;
    private final ConfigurationEditPort edits;
    private final RecordingPort recording;
    private final RecordingPolicy policy = new RecordingPolicy();

    /**
     * Creates the service.
     *
     * @param snapshots    the open workspace
     * @param repositories finding repositories and reading committed files
     * @param edits        reading and writing configuration files
     * @param recording    state and commit in the repository of a configuration
     */
    public PendingChangesService(final WorkspaceSnapshotService snapshots,
            final WorkspaceRepositoryPort repositories, final ConfigurationEditPort edits,
            final RecordingPort recording) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.repositories = Objects.requireNonNull(repositories, "repositories");
        this.edits = Objects.requireNonNull(edits, "edits");
        this.recording = Objects.requireNonNull(recording, "recording");
    }

    /**
     * Commits the changes of a configuration in the repository it lies in, without a run: only this file, nothing
     * else of the repository. The views keep showing the last run.
     *
     * @param application name of the application
     * @param fingerprint fingerprint of the file the user saw
     * @param text        message of the user; {@code null} or blank for the default
     * @return the commit or why there is none
     * @throws DddlensException with {@link DddlensException#FILE_CHANGED} if the file changed since
     */
    public RecordResult commit(final String application, final String fingerprint, final String text) {
        final Path file = configFile(application);
        final EditableText current = edits.read(file);
        if (fingerprint == null || !fingerprint.equals(current.fingerprint())) {
            throw new DddlensException(DddlensException.FILE_CHANGED, "The configuration of " + application
                + " changed since it was shown.");
        }
        final Optional<Path> repository = repositories.locate(file.toAbsolutePath().getParent());
        if (repository.isEmpty()) {
            return new RecordResult(false, null, null, List.of(), RecordingPolicy.Reason.NO_REPOSITORY.name(), null);
        }
        final List<String> changes = recording.changes(repository.get(), List.of(file.toAbsolutePath().normalize()));
        final RecordingPolicy.Reason reason = policy.decide(recording.state(repository.get()), true, changes);
        if (reason != null) {
            return new RecordResult(false, null, null, changes, reason.name(), null);
        }
        final String message = text == null || text.isBlank()
            ? "dddlens: configuration of " + application : text.strip();
        try {
            return new RecordResult(true, recording.commit(repository.get(), changes, message), message, changes, null,
                null);
        } catch (final DddlensException e) {
            return new RecordResult(false, null, message, changes, "REJECTED", e.getMessage());
        }
    }

    /**
     * Returns the uncommitted changes of the configuration of an application.
     *
     * @param application name of the application
     * @return the differences; not changed if the file lies in no repository or equals its last commit
     */
    public View.PendingChanges changes(final String application) {
        final Path file = configFile(application);
        final EditableText text = edits.read(file);
        final Optional<Path> repository = repositories.locate(file.toAbsolutePath().getParent());
        if (repository.isEmpty()) {
            return new View.PendingChanges(ElementRef.application(application), file.toString(), null, false,
                List.of(), text.fingerprint());
        }
        final String committed = committed(repository.get(), file);
        final List<CorrectionResult.ExcerptLine> excerpt = CorrectionResult.excerpt(committed, text.text());
        return new View.PendingChanges(ElementRef.application(application), file.toString(),
            repository.get().toString(), !excerpt.isEmpty(), excerpt, text.fingerprint());
    }

    /**
     * Discards the uncommitted changes of a configuration: the file gets the content of the last commit again.
     *
     * @param application name of the application
     * @param fingerprint fingerprint of the file the user saw
     * @return the changes afterwards
     * @throws DddlensException with {@link DddlensException#FILE_CHANGED} if the file changed since, with
     *                          {@link DddlensException#INVALID_INPUT} if it lies in no repository
     */
    public View.PendingChanges discard(final String application, final String fingerprint) {
        final Path file = configFile(application);
        final Path repository = repositories.locate(file.toAbsolutePath().getParent())
            .orElseThrow(() -> new DddlensException(DddlensException.INVALID_INPUT, "The configuration of "
                + application + " lies in no repository."));
        edits.write(file, fingerprint, committed(repository, file));
        return changes(application);
    }

    private String committed(final Path repository, final Path file) {
        final String commit = repositories.resolve(repository, "HEAD");
        final String relative = repository.toAbsolutePath().normalize()
            .relativize(file.toAbsolutePath().normalize()).toString().replace('\\', '/');
        return repositories.fileAt(repository, commit, relative).orElse("");
    }

    private Path configFile(final String application) {
        final LoadedApplication loaded = snapshots.current().orElseThrow(() -> new DddlensException(
            DddlensException.INVALID_WORKSPACE, "No workspace is open")).application(application)
            .orElseThrow(() -> new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown application "
                + application));
        if (loaded.application().configFile() == null) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "The application " + application
                + " has no configuration file.");
        }
        return loaded.application().configFile();
    }
}
