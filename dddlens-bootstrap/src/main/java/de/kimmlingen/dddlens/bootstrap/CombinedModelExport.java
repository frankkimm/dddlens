package de.kimmlingen.dddlens.bootstrap;

import de.kimmlingen.dddlens.application.diagrams.model.DiagramImages;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.port.out.ModelExportPort;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.output.Document;
import java.util.ArrayList;
import java.util.List;

/**
 * The export of the model in the format the comparisons read, followed by the exports of further formats that
 * extensions offer.
 */
final class CombinedModelExport implements ModelExportPort {

    private final ModelExportPort primary;

    private final List<ModelExportPort> further;

    /**
     * Combines the exports.
     *
     * @param primary the export in the format the comparisons read
     * @param further exports of further formats, in the order of their identifiers
     */
    CombinedModelExport(final ModelExportPort primary, final List<ModelExportPort> further) {
        this.primary = primary;
        this.further = List.copyOf(further);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Document export(final ArchitectureModel model, final RenderingEnvironment environment) {
        return primary.export(model, environment);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Document export(final ArchitectureModel model, final RenderingEnvironment environment,
            final List<DiagramImages> diagrams) {
        return primary.export(model, environment, diagrams);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Document> exports(final ArchitectureModel model, final RenderingEnvironment environment,
            final List<DiagramImages> diagrams) {
        final List<Document> documents = new ArrayList<>(primary.exports(model, environment, diagrams));
        further.forEach(export -> documents.addAll(export.exports(model, environment, diagrams)));
        return documents;
    }
}
