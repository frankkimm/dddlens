package de.kimmlingen.dddlens.application.exploration.usecase;

import de.kimmlingen.dddlens.application.deployment.port.out.DeploymentAnalysisPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.port.in.FetchChartDependenciesUseCase;
import de.kimmlingen.dddlens.application.exploration.service.DeploymentSourceLocator;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.domain.deployment.DependencyBuild;
import de.kimmlingen.dddlens.domain.deployment.DeploymentSettings;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Fetches the dependencies of a chart in the copy the last run fetched; only charts the deliveries name count.
 */
public class FetchChartDependenciesHandler implements FetchChartDependenciesUseCase {

    private final WorkspaceSnapshotService snapshots;
    private final DeploymentSourceLocator copies;
    private final DeploymentAnalysisPort analysis;

    /**
     * Creates the handler.
     *
     * @param snapshots the open workspace
     * @param copies    finding the chart in its copy
     * @param analysis  fetching the dependencies
     */
    public FetchChartDependenciesHandler(final WorkspaceSnapshotService snapshots,
            final DeploymentSourceLocator copies, final DeploymentAnalysisPort analysis) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.copies = Objects.requireNonNull(copies, "copies");
        this.analysis = Objects.requireNonNull(analysis, "analysis");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public DependencyBuild execute(final String repository, final String ref, final String path) {
        final WorkspaceSnapshot snapshot = snapshots.current().orElseThrow(() -> new DddlensException(
            DddlensException.INVALID_WORKSPACE, "No workspace is open"));
        final Path chart = copies.locate(snapshot, repository, ref, path).file();
        if (!Files.isRegularFile(chart.resolve("Chart.yaml"))) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown chart " + path + " of "
                + repository);
        }
        return analysis.buildDependencies(chart, DeploymentSettings.DEPENDENCY_TIMEOUT);
    }
}
