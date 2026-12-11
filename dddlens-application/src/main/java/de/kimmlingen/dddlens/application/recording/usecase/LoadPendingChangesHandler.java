package de.kimmlingen.dddlens.application.recording.usecase;

import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.recording.port.in.LoadPendingChangesUseCase;
import de.kimmlingen.dddlens.application.recording.service.PendingChangesService;
import java.util.Objects;

/**
 * Loads the uncommitted changes of a configuration.
 */
public class LoadPendingChangesHandler implements LoadPendingChangesUseCase {

    private final PendingChangesService changes;

    /**
     * Creates the handler.
     *
     * @param changes uncommitted changes of configurations
     */
    public LoadPendingChangesHandler(final PendingChangesService changes) {
        this.changes = Objects.requireNonNull(changes, "changes");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public View.PendingChanges execute(final String application) {
        return changes.changes(application);
    }
}
