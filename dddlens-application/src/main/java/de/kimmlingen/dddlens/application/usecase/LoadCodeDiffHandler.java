package de.kimmlingen.dddlens.application.usecase;

import de.kimmlingen.dddlens.application.model.view.View;
import de.kimmlingen.dddlens.application.port.in.LoadCodeDiffUseCase;
import de.kimmlingen.dddlens.application.service.CodeChangesService;
import java.util.Objects;

/**
 * Loads the difference of one file of a documented project between two states.
 */
public class LoadCodeDiffHandler implements LoadCodeDiffUseCase {

    private final CodeChangesService changes;

    /**
     * Creates the handler.
     *
     * @param changes changes of the code between states
     */
    public LoadCodeDiffHandler(final CodeChangesService changes) {
        this.changes = Objects.requireNonNull(changes, "changes");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public View.CodeDiff execute(final String application, final String from, final String to, final String path) {
        return changes.diff(application, from, to, path);
    }
}
