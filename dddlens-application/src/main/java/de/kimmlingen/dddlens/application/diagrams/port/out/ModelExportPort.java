package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.application.diagrams.model.DiagramImages;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.output.Document;
import java.util.List;

/**
 * Exports the architecture model in a machine-readable, versioned format for tools that build on it.
 */
public interface ModelExportPort {

    /**
     * Exports the model deterministically.
     *
     * @param model       the model including all findings of the run
     * @param environment rendering environment (configuration, language, file names)
     * @return the export with its file name
     */
    Document export(ArchitectureModel model, RenderingEnvironment environment);

    /**
     * Exports the model deterministically together with the diagrams of the run and their images.
     *
     * @param model       the model including all findings of the run
     * @param environment rendering environment (configuration, language, file names)
     * @param diagrams    the diagrams with the images written of them; empty leaves the section out
     * @return the export with its file name
     */
    default Document export(final ArchitectureModel model, final RenderingEnvironment environment,
            final List<DiagramImages> diagrams) {
        return export(model, environment);
    }

    /**
     * Exports the model in every format of the run: the export itself and those of further formats. Without further
     * formats this is the export alone.
     *
     * @param model       the model including all findings of the run
     * @param environment rendering environment (configuration, language, file names)
     * @param diagrams    the diagrams with the images written of them; empty leaves the section out
     * @return the exports with their file names, the first one in the format the comparisons read
     */
    default List<Document> exports(final ArchitectureModel model, final RenderingEnvironment environment,
            final List<DiagramImages> diagrams) {
        return List.of(export(model, environment, diagrams));
    }
}
