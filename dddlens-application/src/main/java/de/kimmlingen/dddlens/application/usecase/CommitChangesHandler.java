package de.kimmlingen.dddlens.application.usecase;

import de.kimmlingen.dddlens.application.model.view.RecordResult;
import de.kimmlingen.dddlens.application.port.in.CommitChangesUseCase;
import de.kimmlingen.dddlens.application.service.PendingChangesService;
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
