package de.kimmlingen.dddlens.application.history.usecase;

import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.history.port.in.LoadComparisonUseCase;
import de.kimmlingen.dddlens.application.history.service.ComparisonService;
import java.util.Objects;

/**
 * Compares two states of the workspace.
 */
public class LoadComparisonHandler implements LoadComparisonUseCase {

    private final ComparisonService comparisons;

    /**
     * Creates the handler.
     *
     * @param comparisons comparison of states
     */
    public LoadComparisonHandler(final ComparisonService comparisons) {
        this.comparisons = Objects.requireNonNull(comparisons, "comparisons");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public View.Comparison execute(final String from, final String to) {
        return comparisons.compare(from, to);
    }
}
