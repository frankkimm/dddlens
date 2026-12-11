package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import java.util.List;

/**
 * Draws the views of the use cases: one diagram per view, the participants in frames per layer from left to right,
 * within a layer in frames per part of a partitioned application.
 */
public interface UseCaseDiagramPort {

    /**
     * Draws the views.
     *
     * @param views       the views of the use cases
     * @param model       the model; provides the roles and the parts
     * @param environment configuration and versions of the run
     * @return one diagram per view, in the order of the views
     */
    List<Diagram> render(List<UseCaseView> views, ArchitectureModel model, RenderingEnvironment environment);
}
