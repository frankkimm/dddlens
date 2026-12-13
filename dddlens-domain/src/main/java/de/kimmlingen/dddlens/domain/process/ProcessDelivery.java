package de.kimmlingen.dddlens.domain.process;

/**
 * Where the application holding a process is delivered: one delivery of it into one environment.
 *
 * @param environment name of the environment
 * @param definition  name of the definition of the delivery
 * @param chart       name and version of the chart
 * @param release     name the resources are rendered with
 * @param namespace   target namespace
 * @param tree        link to the tree of resources of the application in the environment; empty without one
 */
public record ProcessDelivery(String environment, String definition, String chart, String release,
        String namespace, String tree) {

    /**
     * Validates the components; missing texts become empty.
     *
     * @param environment not blank
     * @param definition  {@code null} becomes empty
     * @param chart       {@code null} becomes empty
     * @param release     {@code null} becomes empty
     * @param namespace   {@code null} becomes empty
     * @param tree        {@code null} becomes empty
     */
    public ProcessDelivery {
        if (environment == null || environment.isBlank()) {
            throw new IllegalArgumentException("a delivery of a process needs an environment");
        }
        definition = definition == null ? "" : definition;
        chart = chart == null ? "" : chart;
        release = release == null ? "" : release;
        namespace = namespace == null ? "" : namespace;
        tree = tree == null ? "" : tree;
    }

    /**
     * Creates a delivery without link to a tree of resources.
     *
     * @param environment not blank
     * @param definition  name of the definition
     * @param chart       name and version of the chart
     * @param release     name of the release
     * @param namespace   target namespace
     */
    public ProcessDelivery(final String environment, final String definition, final String chart,
            final String release, final String namespace) {
        this(environment, definition, chart, release, namespace, "");
    }
}
