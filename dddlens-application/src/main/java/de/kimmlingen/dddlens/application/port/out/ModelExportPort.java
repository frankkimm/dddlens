package de.kimmlingen.dddlens.application.port.out;

import de.kimmlingen.dddlens.application.model.DiagramImages;
import de.kimmlingen.dddlens.application.model.RenderingEnvironment;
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
}
