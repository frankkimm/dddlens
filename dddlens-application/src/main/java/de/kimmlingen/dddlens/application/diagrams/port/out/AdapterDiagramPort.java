package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import java.util.List;

/**
 * Renders the adapter diagrams: overviews of inbound and outbound adapters, one diagram per inbound adapter and one
 * per configured group of outbound adapters.
 */
public interface AdapterDiagramPort {

    /**
     * Renders the adapter diagrams as nomnoml text.
     *
     * @param model       the model; provides the roles of domain and application types
     * @param environment configuration and class input; the configuration contains the {@code adapters} section
     * @return the diagrams, overviews first
     */
    List<Diagram> render(ArchitectureModel model, RenderingEnvironment environment);
}
