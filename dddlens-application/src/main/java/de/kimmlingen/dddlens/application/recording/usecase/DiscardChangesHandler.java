package de.kimmlingen.dddlens.application.recording.usecase;

import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.recording.port.in.DiscardChangesUseCase;
import de.kimmlingen.dddlens.application.recording.service.PendingChangesService;
import java.util.Objects;

/**
 * Discards the uncommitted changes of a configuration.
 */
public class DiscardChangesHandler implements DiscardChangesUseCase {

    private final PendingChangesService changes;

    /**
     * Creates the handler.
     *
     * @param changes uncommitted changes of configurations
     */
    public DiscardChangesHandler(final PendingChangesService changes) {
        this.changes = Objects.requireNonNull(changes, "changes");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public View.PendingChanges execute(final String application, final String fingerprint) {
        return changes.discard(application, fingerprint);
    }
}
