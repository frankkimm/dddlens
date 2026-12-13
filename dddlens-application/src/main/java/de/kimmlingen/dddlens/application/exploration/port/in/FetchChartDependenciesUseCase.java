package de.kimmlingen.dddlens.application.exploration.port.in;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.deployment.DependencyBuild;

/**
 * Fetches the charts a chart of the deliveries depends on into its copy, as {@code helm dependency build} does, so
 * that the next run renders them along. It contacts the repositories the chart names, with the configuration of Helm
 * of the user.
 */
public interface FetchChartDependenciesUseCase {

    /**
     * Fetches the dependencies of a chart.
     *
     * @param repository address of the repository of the chart as named in the deliveries
     * @param ref        branch, tag or commit as named
     * @param path       the folder of the chart in the repository
     * @return whether the dependencies are in place, or why not
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for a chart the deliveries do not
     *                          name or without a copy
     */
    DependencyBuild execute(String repository, String ref, String path);
}
