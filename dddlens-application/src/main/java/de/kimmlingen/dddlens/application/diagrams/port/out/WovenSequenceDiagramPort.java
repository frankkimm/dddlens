package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import java.util.List;

/**
 * Renders one sequence diagram per writing application service of a model with aggregates, from the woven copies of
 * the classes: services processing a command that is no query and the services named in
 * {@code diagrams.sequenceEntryPoints}.
 */
public interface WovenSequenceDiagramPort {

    /**
     * Renders the sequence diagrams as PlantUML text. Requires the woven copies of the classes.
     *
     * @param model       the model
     * @param environment configuration, class input and woven classes
     * @return the diagrams
     */
    List<Diagram> render(ArchitectureModel model, RenderingEnvironment environment);
}
