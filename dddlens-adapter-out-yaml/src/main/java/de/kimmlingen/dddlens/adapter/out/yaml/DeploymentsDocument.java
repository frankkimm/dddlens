package de.kimmlingen.dddlens.adapter.out.yaml;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * The deliveries of a workspace file as read by Jackson.
 *
 * @param sources      repositories with definitions of deliveries or with charts
 * @param repositories mappings of addresses of repositories
 * @param environments naming of the environments
 * @param timeout      time limit per chart, e.g. {@code 60s}
 * @param helm         installed rendering tool to fall back on
 * @param buildDependencies whether runs fetch missing dependencies of charts; {@code null} for the default, on
 */
record DeploymentsDocument(@JsonProperty(required = true) List<SourceDocument> sources,
        List<MappingDocument> repositories, EnvironmentsDocument environments, String timeout, String helm,
        Boolean buildDependencies) {

    /**
     * A repository with definitions or charts.
     *
     * @param repository address or path
     * @param ref        branch, tag or commit
     * @param paths      folders or files with definitions
     * @param charts     charts delivered without a definition
     */
    record SourceDocument(@JsonProperty(required = true) String repository, String ref, List<String> paths,
            List<ChartDocument> charts) {
    }

    /**
     * A chart delivered without a definition.
     *
     * @param path         path of the chart
     * @param environments the environments it is delivered to
     */
    record ChartDocument(@JsonProperty(required = true) String path, List<ChartEnvironmentDocument> environments) {
    }

    /**
     * An environment of a chart without definition.
     *
     * @param name      name of the environment
     * @param namespace namespace
     * @param values    files of values in their order
     */
    record ChartEnvironmentDocument(@JsonProperty(required = true) String name, String namespace,
            List<String> values) {
    }

    /**
     * A mapping of addresses.
     *
     * @param from prefix as written in definitions
     * @param to   replacement
     */
    record MappingDocument(@JsonProperty(required = true) String from, @JsonProperty(required = true) String to) {
    }

    /**
     * Naming of the environments.
     *
     * @param pattern regular expression with named groups
     * @param from    {@code namespace} or {@code application}
     */
    record EnvironmentsDocument(String pattern, String from) {
    }

    /**
     * Images and charts of an application.
     *
     * @param images names of images
     * @param charts paths or names of charts
     */
    record HintsDocument(List<String> images, List<String> charts) {
    }
}
