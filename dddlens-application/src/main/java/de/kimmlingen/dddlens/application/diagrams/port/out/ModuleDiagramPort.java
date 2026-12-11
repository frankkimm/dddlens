package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import java.util.Optional;

/**
 * Draws the Maven modules of the application: one frame per layer, one box per module, one arrow per dependency;
 * dependencies against the direction of the layers carry the number of their finding.
 */
public interface ModuleDiagramPort {

    /**
     * Draws the module diagram.
     *
     * @param model       the model with its modules
     * @param environment configuration and versions of the run
     * @return the diagram; empty with fewer than two analysed modules
     */
    Optional<Diagram> render(ArchitectureModel model, RenderingEnvironment environment);
}
