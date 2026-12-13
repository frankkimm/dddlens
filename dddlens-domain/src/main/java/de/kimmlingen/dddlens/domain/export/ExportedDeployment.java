package de.kimmlingen.dddlens.domain.export;

import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.ResourceTreeDrawing;
import java.util.List;
import java.util.Optional;

/**
 * The deliveries and the catalogue of an export of a system as read back, with the drawings of the trees of
 * resources as the run drew them.
 *
 * @param model   the deliveries
 * @param trees   the drawings, one per application and environment
 * @param catalog the software catalogue
 */
public record ExportedDeployment(DeploymentModel model, List<ResourceTreeDrawing> trees, Catalog catalog) {

    /** Without deliveries and catalogue. */
    public static final ExportedDeployment NONE = new ExportedDeployment(null, null, null);

    /**
     * Normalises the components.
     *
     * @param model   {@code null} becomes {@link DeploymentModel#NONE}
     * @param trees   {@code null} becomes empty
     * @param catalog {@code null} becomes {@link Catalog#NONE}
     */
    public ExportedDeployment {
        model = model == null ? DeploymentModel.NONE : model;
        trees = trees == null ? List.of() : List.copyOf(trees);
        catalog = catalog == null ? Catalog.NONE : catalog;
    }

    /**
     * Whether there is anything to show.
     *
     * @return {@code true} without deliveries and catalogue entries
     */
    public boolean isEmpty() {
        return model.isEmpty() && catalog.isEmpty();
    }

    /**
     * The drawing of an application in an environment.
     *
     * @param environment the environment
     * @param application the application
     * @return the drawing, if the run drew one
     */
    public Optional<ResourceTreeDrawing> tree(final String environment, final String application) {
        return trees.stream().filter(tree -> tree.environment().equals(environment)
            && tree.application().equals(application)).findFirst();
    }
}
