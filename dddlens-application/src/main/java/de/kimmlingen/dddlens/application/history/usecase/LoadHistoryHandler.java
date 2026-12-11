package de.kimmlingen.dddlens.application.history.usecase;

import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.history.port.in.LoadHistoryUseCase;
import de.kimmlingen.dddlens.application.history.service.HistoryService;
import java.util.Objects;

/**
 * Loads the history of an application.
 */
public class LoadHistoryHandler implements LoadHistoryUseCase {

    private final HistoryService history;

    /**
     * Creates the handler.
     *
     * @param history history of applications
     */
    public LoadHistoryHandler(final HistoryService history) {
        this.history = Objects.requireNonNull(history, "history");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public View.History execute(final String application, final int skip, final int limit) {
        return history.history(application, skip, limit);
    }
}
