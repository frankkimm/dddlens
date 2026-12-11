package de.kimmlingen.dddlens.application.recording.usecase;

import de.kimmlingen.dddlens.application.exploration.model.view.RecordResult;
import de.kimmlingen.dddlens.application.recording.port.in.CommitChangesUseCase;
import de.kimmlingen.dddlens.application.recording.service.PendingChangesService;
import java.util.Objects;

/**
 * Commits the uncommitted changes of a configuration, without a run.
 */
public class CommitChangesHandler implements CommitChangesUseCase {

    private final PendingChangesService changes;

    /**
     * Creates the handler.
     *
     * @param changes uncommitted changes of configurations
     */
    public CommitChangesHandler(final PendingChangesService changes) {
        this.changes = Objects.requireNonNull(changes, "changes");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public RecordResult execute(final String application, final String fingerprint, final String message) {
        return changes.commit(application, fingerprint, message);
    }
}
