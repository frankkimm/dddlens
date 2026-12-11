package de.kimmlingen.dddlens.application.comparison.usecase;

import de.kimmlingen.dddlens.application.comparison.model.ModelDiffResult;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareModelsCommand;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareModelsUseCase;
import de.kimmlingen.dddlens.application.comparison.service.DiffService;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import java.util.Objects;

/**
 * Compares two model exports: reads both, compares them and writes report and result.
 */
public class CompareModelsHandler implements CompareModelsUseCase {

    private final DiffService diffs;

    /**
     * Creates the handler.
     *
     * @param diffs shared steps of the comparisons
     */
    public CompareModelsHandler(final DiffService diffs) {
        this.diffs = Objects.requireNonNull(diffs, "diffs");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ModelDiffResult execute(final CompareModelsCommand command) {
        final ExportedModel from = diffs.read(command.from());
        final ExportedModel to = diffs.read(command.to());
        return diffs.finish(diffs.compare(from, to), command.conditions(), command.output());
    }
}
