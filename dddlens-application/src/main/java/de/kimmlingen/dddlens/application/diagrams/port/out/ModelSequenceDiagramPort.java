package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import java.util.List;

/**
 * Renders one sequence diagram per writing application service of a model without aggregates, directly from the
 * model: services processing a command that is no query and the services named in
 * {@code diagrams.sequenceEntryPoints}.
 */
public interface ModelSequenceDiagramPort {

    /**
     * Renders the sequence diagrams from the call order recorded in the model. Needs no woven classes.
     *
     * @param model       the model
     * @param environment configuration and class input
     * @return the diagrams
     */
    List<Diagram> render(ArchitectureModel model, RenderingEnvironment environment);
}
