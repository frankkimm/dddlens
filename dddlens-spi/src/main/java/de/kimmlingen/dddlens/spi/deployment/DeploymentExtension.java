package de.kimmlingen.dddlens.spi.deployment;

import de.kimmlingen.dddlens.spi.DddlensExtension;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Reads descriptions of deliveries and the resources they create. Every hook has a default that provides nothing, so
 * an extension implements only what it knows: one reads definitions, one renders charts, others interpret the
 * rendered resources and provide their icons.
 */
public interface DeploymentExtension extends DddlensExtension {

    /**
     * Reads the definitions of deliveries in the files of a fetched state.
     *
     * @param files the files
     * @return the definitions found; the default finds none
     */
    default List<DefinitionFact> definitions(final DeploymentFiles files) {
        return List.of();
    }

    /**
     * Renders the resources of a chart. Never downloads anything; an error of the chart is a result.
     *
     * @param request chart, values, release, namespace and time limit
     * @return the manifests or the failure; the default renders nothing
     */
    default RenderResult render(final ChartRequest request) {
        return RenderResult.NOT_AVAILABLE;
    }

    /**
     * Fetches the charts a chart depends on into its folder {@code charts/}, as {@code helm dependency build} does.
     * Unlike rendering, this contacts the repositories the chart names, with the configuration of Helm of the user;
     * dddlens calls it only when the workspace or the user asks for it.
     *
     * @param chart   the folder of the chart
     * @param timeout the time limit
     * @return whether the dependencies are in place, or why not; the default fetches nothing
     */
    default DependencyBuild buildDependencies(final Path chart, final Duration timeout) {
        return DependencyBuild.NOT_AVAILABLE;
    }

    /**
     * Understands a rendered resource as a neutral concept.
     *
     * @param document the resource
     * @return the concept, if the extension knows the kind; the default knows none
     */
    default Optional<ConceptFact> interpret(final ResourceDocument document) {
        return Optional.empty();
    }

    /**
     * Provides the icons of the kinds of resources the extension knows.
     *
     * @return the icons; the default provides none
     */
    default List<IconFact> icons() {
        return List.of();
    }
}
