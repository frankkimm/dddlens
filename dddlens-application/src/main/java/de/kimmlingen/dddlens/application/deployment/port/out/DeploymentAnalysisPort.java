package de.kimmlingen.dddlens.application.deployment.port.out;

import de.kimmlingen.dddlens.domain.deployment.ChartRequest;
import de.kimmlingen.dddlens.domain.deployment.DefinitionFiles;
import de.kimmlingen.dddlens.domain.deployment.DependencyBuild;
import de.kimmlingen.dddlens.domain.deployment.DeliveryDefinition;
import de.kimmlingen.dddlens.domain.deployment.RenderResult;
import de.kimmlingen.dddlens.domain.deployment.ResourceIcon;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Understands deliveries with the extensions of the run: reads definitions, renders charts, interprets the rendered
 * resources and provides the icons of their kinds.
 */
public interface DeploymentAnalysisPort {

    /**
     * Tells whether any extension for deliveries is loaded.
     *
     * @return {@code true} if deliveries can be read
     */
    boolean available();

    /**
     * Why no extension for deliveries is loaded although the workspace needs one, e.g. because the module could not
     * be resolved without network access.
     *
     * @return the reason; empty if extensions are loaded or no reason is known
     */
    default String unavailable() {
        return "";
    }

    /**
     * Reads the definitions of deliveries in the files of a fetched state.
     *
     * @param files the files
     * @return the definitions, in the order of the files
     */
    List<DeliveryDefinition> definitions(DefinitionFiles files);

    /**
     * Renders a chart and interprets the resources.
     *
     * @param request chart, values, release, namespace and time limit
     * @return the resources, each with its concept if an extension knows its kind, or why there are none
     */
    RenderResult render(ChartRequest request);

    /**
     * Fetches the charts a chart depends on into its folder {@code charts/}, with the configuration of Helm of the
     * user. This contacts the repositories the chart names.
     *
     * @param chart   the folder of the chart
     * @param timeout the time limit
     * @return whether the dependencies are in place, or why not; the default fetches nothing
     */
    default DependencyBuild buildDependencies(final Path chart, final Duration timeout) {
        return DependencyBuild.NOT_AVAILABLE;
    }

    /**
     * The icons of the kinds of resources the extensions know.
     *
     * @return the icons by kind
     */
    Map<String, ResourceIcon> icons();
}
