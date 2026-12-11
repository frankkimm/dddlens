package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import java.util.List;

/**
 * Own renderers: diagrams rendered directly from the model, legend and PlantUML conversion.
 */
public interface DiagramRenderPort {

    /**
     * Renders diagrams that are not rendered by the domain diagram renderer.
     *
     * @param model       the model
     * @param specs       diagrams to render
     * @param environment rendering environment
     * @return the diagrams in the order of the specs
     */
    List<Diagram> render(ArchitectureModel model, List<DiagramSpec> specs, RenderingEnvironment environment);

    /**
     * Completes a diagram: adds the legend and the PlantUML version.
     *
     * @param diagram     the diagram with nomnoml text
     * @param environment rendering environment (language, layout)
     * @return the completed diagram
     */
    Diagram complete(Diagram diagram, RenderingEnvironment environment);
}
