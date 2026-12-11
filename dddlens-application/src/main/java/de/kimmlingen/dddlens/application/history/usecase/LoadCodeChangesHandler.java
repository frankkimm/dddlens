package de.kimmlingen.dddlens.application.history.usecase;

import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.history.port.in.LoadCodeChangesUseCase;
import de.kimmlingen.dddlens.application.history.service.CodeChangesService;
import java.util.Objects;

/**
 * Loads the changes of the code of the documented projects between two states.
 */
public class LoadCodeChangesHandler implements LoadCodeChangesUseCase {

    private final CodeChangesService changes;

    /**
     * Creates the handler.
     *
     * @param changes changes of the code between states
     */
    public LoadCodeChangesHandler(final CodeChangesService changes) {
        this.changes = Objects.requireNonNull(changes, "changes");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public View.CodeChanges execute(final String application, final String from, final String to) {
        return changes.changes(application, from, to);
    }
}
