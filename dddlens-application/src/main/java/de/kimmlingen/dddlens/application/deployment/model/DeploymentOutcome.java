package de.kimmlingen.dddlens.application.deployment.model;

import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import java.util.List;

/**
 * What a run learned about the deliveries and the catalogue of a workspace.
 *
 * @param deployment the deliveries
 * @param catalog    the catalogue
 * @param findings   findings about both
 */
public record DeploymentOutcome(DeploymentModel deployment, Catalog catalog, List<SystemFinding> findings) {

    /** Nothing named. */
    public static final DeploymentOutcome NONE = new DeploymentOutcome(null, null, null);

    /**
     * Copies.
     *
     * @param deployment {@code null} becomes none
     * @param catalog    {@code null} becomes none
     * @param findings   {@code null} becomes empty
     */
    public DeploymentOutcome {
        deployment = deployment == null ? DeploymentModel.NONE : deployment;
        catalog = catalog == null ? Catalog.NONE : catalog;
        findings = findings == null ? List.of() : List.copyOf(findings);
    }
}
