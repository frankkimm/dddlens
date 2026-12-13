package de.kimmlingen.dddlens.domain.deployment;

import java.util.List;
import java.util.Objects;

/**
 * A delivery: one chart with its values into one namespace of one environment, and the resources it creates.
 *
 * @param definition   name of the definition it comes from
 * @param chart        the chart
 * @param values       the files of values in the order they are applied
 * @param namespace    target namespace
 * @param environment  name of the environment
 * @param release      name the resources are rendered with
 * @param applications the applications of the workspace it delivers, sorted
 * @param rendering    whether its resources could be rendered
 * @param message      message of the rendering tool if not rendered; empty otherwise
 * @param resources    the rendered resources, sorted
 */
public record Delivery(String definition, ChartSource chart, List<ValuesSource> values, String namespace,
        String environment, String release, List<String> applications, Rendering rendering, String message,
        List<Resource> resources) implements Comparable<Delivery> {

    /**
     * Validates, copies and sorts.
     *
     * @param definition   not blank
     * @param chart        not {@code null}
     * @param values       {@code null} becomes empty
     * @param namespace    {@code null} becomes empty
     * @param environment  not blank
     * @param release      {@code null} becomes the definition
     * @param applications {@code null} becomes empty
     * @param rendering    not {@code null}
     * @param message      {@code null} becomes empty
     * @param resources    {@code null} becomes empty
     */
    public Delivery {
        if (definition == null || definition.isBlank() || environment == null || environment.isBlank()) {
            throw new IllegalArgumentException("a delivery needs a definition and an environment");
        }
        Objects.requireNonNull(chart, "chart");
        Objects.requireNonNull(rendering, "rendering");
        values = values == null ? List.of() : List.copyOf(values);
        namespace = namespace == null ? "" : namespace;
        release = release == null || release.isBlank() ? definition : release;
        applications = applications == null ? List.of() : applications.stream().distinct().sorted().toList();
        message = message == null ? "" : message;
        resources = resources == null ? List.of() : resources.stream().sorted().toList();
    }

    /**
     * Key of the delivery, unique in a run: environment, definition and chart.
     *
     * @return e.g. {@code test/order-test/charts/order}
     */
    public String id() {
        return environment + "/" + definition + "/" + chart.path();
    }

    /**
     * Returns the delivery with its resources and applications.
     *
     * @param assigned the applications
     * @param rendered the resources
     * @return the delivery
     */
    public Delivery with(final List<String> assigned, final List<Resource> rendered) {
        return new Delivery(definition, chart, values, namespace, environment, release, assigned, rendering,
            message, rendered);
    }

    /**
     * Returns the delivery as rendered or not.
     *
     * @param state   the state
     * @param text    message of the tool
     * @param created the resources
     * @return the delivery
     */
    public Delivery rendered(final Rendering state, final String text, final List<Resource> created) {
        return new Delivery(definition, chart, values, namespace, environment, release, applications, state, text,
            created);
    }

    /**
     * Whether it delivers an application.
     *
     * @param application name of the application
     * @return {@code true} if so
     */
    public boolean delivers(final String application) {
        return applications.contains(application);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int compareTo(final Delivery other) {
        return id().compareTo(Objects.requireNonNull(other, "other").id());
    }

    /** Whether the resources of a delivery could be rendered. */
    public enum Rendering {

        /** Rendered. */
        RENDERED,

        /** The chart could not be rendered. */
        NOT_RENDERED,

        /** The chart is not in the workspace; only its definition is known. */
        NOT_IN_WORKSPACE
    }

    /**
     * The chart of a delivery.
     *
     * @param repository  address as written in the definition
     * @param reachedAs   address it was fetched from, after the mapping of the workspace
     * @param ref         branch, tag or commit as written
     * @param commit      the commit it was fetched at; empty if not fetched
     * @param path        path of the chart inside the repository
     * @param name        name of the chart; empty if not read
     * @param version     version of the chart; empty if not read
     * @param appVersion  version of the application of the chart; empty if not read
     */
    public record ChartSource(String repository, String reachedAs, String ref, String commit, String path,
            String name, String version, String appVersion) {

        /**
         * Validates.
         *
         * @param repository not {@code null}
         * @param reachedAs  {@code null} becomes the repository
         * @param ref        {@code null} becomes empty
         * @param commit     {@code null} becomes empty
         * @param path       {@code null} becomes {@code .}
         * @param name       {@code null} becomes empty
         * @param version    {@code null} becomes empty
         * @param appVersion {@code null} becomes empty
         */
        public ChartSource {
            Objects.requireNonNull(repository, "repository");
            reachedAs = reachedAs == null ? repository : reachedAs;
            ref = ref == null ? "" : ref;
            commit = commit == null ? "" : commit;
            path = path == null || path.isBlank() ? "." : path;
            name = name == null ? "" : name;
            version = version == null ? "" : version;
            appVersion = appVersion == null ? "" : appVersion;
        }

        /**
         * Returns the path of a template in the repository. A chart path naming a single file of plain manifests
         * has its templates next to it, in its folder.
         *
         * @param template path of the template inside the chart or its folder
         * @return the path inside the repository
         */
        public String file(final String template) {
            final boolean single = path.matches("(?i).+\\.ya?ml");
            final String folder = single ? (path.contains("/") ? path.substring(0, path.lastIndexOf('/')) : ".")
                : path;
            return folder + "/" + template;
        }
    }

    /**
     * A file of values of a delivery.
     *
     * @param repository address as written
     * @param ref        branch, tag or commit as written
     * @param commit     the commit it was fetched at; empty if not fetched
     * @param path       path inside the repository
     * @param exists     whether the file exists in the fetched state
     */
    public record ValuesSource(String repository, String ref, String commit, String path, boolean exists) {

        /**
         * Validates.
         *
         * @param repository not {@code null}
         * @param ref        {@code null} becomes empty
         * @param commit     {@code null} becomes empty
         * @param path       not {@code null}
         * @param exists     exists
         */
        public ValuesSource {
            Objects.requireNonNull(repository, "repository");
            Objects.requireNonNull(path, "path");
            ref = ref == null ? "" : ref;
            commit = commit == null ? "" : commit;
        }
    }
}
