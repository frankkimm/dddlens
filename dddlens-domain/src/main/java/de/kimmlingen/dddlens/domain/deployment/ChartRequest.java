package de.kimmlingen.dddlens.domain.deployment;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * A request to render the resources of a chart.
 *
 * @param chart     folder of the chart
 * @param values    files of values in the order they are applied
 * @param release   name of the release
 * @param namespace target namespace
 * @param timeout   time limit
 * @param tool      installed rendering tool to fall back on; {@code null} to search for one
 */
public record ChartRequest(Path chart, List<Path> values, String release, String namespace, Duration timeout,
        Path tool) {

    /** Default time limit per chart. */
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(60);

    /**
     * Validates and copies.
     *
     * @param chart     not {@code null}
     * @param values    {@code null} becomes empty
     * @param release   not blank
     * @param namespace namespace; {@code null} becomes {@code default}
     * @param timeout   {@code null} becomes {@link #DEFAULT_TIMEOUT}
     * @param tool      tool or {@code null}
     */
    public ChartRequest {
        Objects.requireNonNull(chart, "chart");
        if (release == null || release.isBlank()) {
            throw new IllegalArgumentException("a release needs a name");
        }
        values = values == null ? List.of() : List.copyOf(values);
        namespace = namespace == null || namespace.isBlank() ? "default" : namespace;
        timeout = timeout == null ? DEFAULT_TIMEOUT : timeout;
    }
}
