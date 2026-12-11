package de.kimmlingen.dddlens.application.rolemodel.port.out;

import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.domain.diagram.EnhancementPlan;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;

/**
 * Weaves roles into copies of classes for rendering.
 */
public interface EnhancementPort {

    /**
     * Writes woven copies into {@link RenderingEnvironment#enhancedClasses()}; original classes are never written.
     *
     * @param plan        types and roles to weave
     * @param model       the model (for identities and managed aggregates)
     * @param environment rendering environment
     */
    void enhance(EnhancementPlan plan, ArchitectureModel model, RenderingEnvironment environment);
}
