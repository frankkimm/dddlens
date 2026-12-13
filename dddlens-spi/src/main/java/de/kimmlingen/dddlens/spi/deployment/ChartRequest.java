package de.kimmlingen.dddlens.spi.deployment;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * A request to render the resources of a chart. Rendering never downloads anything.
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

    /**
     * Validates and copies.
     *
     * @param chart     not {@code null}
     * @param values    {@code null} becomes empty
     * @param release   not blank
     * @param namespace not blank
     * @param timeout   not {@code null}
     * @param tool      tool or {@code null}
     */
    public ChartRequest {
        Objects.requireNonNull(chart, "chart");
        Objects.requireNonNull(timeout, "timeout");
        if (release == null || release.isBlank() || namespace == null || namespace.isBlank()) {
            throw new IllegalArgumentException("a request needs a release and a namespace");
        }
        values = values == null ? List.of() : List.copyOf(values);
    }
}
