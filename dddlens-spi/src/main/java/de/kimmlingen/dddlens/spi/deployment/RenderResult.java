package de.kimmlingen.dddlens.spi.deployment;

import java.util.List;
import java.util.Objects;

/**
 * The manifests rendered from a chart, or why there are none. An error of the chart is a result, not an exception.
 *
 * @param manifests the rendered manifests as one text of YAML documents; empty if not rendered
 * @param failure   why nothing was rendered; {@code null} if rendered
 * @param message   the message of the rendering tool; empty if rendered
 * @param omitted   charts the chart depends on that are not at hand and were left out of the rendering
 */
public record RenderResult(String manifests, Failure failure, String message, List<Dependency> omitted) {

    /** Nothing to say: the extension does not render. */
    public static final RenderResult NOT_AVAILABLE = new RenderResult("", Failure.NOT_AVAILABLE, "");

    /**
     * Copies.
     *
     * @param manifests {@code null} becomes empty
     * @param failure   failure or {@code null}
     * @param message   {@code null} becomes empty
     * @param omitted   {@code null} becomes empty
     */
    public RenderResult {
        manifests = manifests == null ? "" : manifests;
        message = message == null ? "" : message;
        omitted = omitted == null ? List.of() : List.copyOf(omitted);
    }

    /**
     * A result without left out dependencies.
     *
     * @param manifests {@code null} becomes empty
     * @param failure   failure or {@code null}
     * @param message   {@code null} becomes empty
     */
    public RenderResult(final String manifests, final Failure failure, final String message) {
        this(manifests, failure, message, List.of());
    }

    /**
     * Rendered manifests.
     *
     * @param manifests the text
     * @return the result
     */
    public static RenderResult rendered(final String manifests) {
        return new RenderResult(manifests, null, "");
    }

    /**
     * Nothing rendered.
     *
     * @param failure why
     * @param message message of the tool
     * @return the result
     */
    public static RenderResult failed(final Failure failure, final String message) {
        return new RenderResult("", Objects.requireNonNull(failure, "failure"), message);
    }

    /**
     * The same result with the dependencies that were left out.
     *
     * @param dependencies the dependencies; {@code null} for none
     * @return the result
     */
    public RenderResult withOmitted(final List<Dependency> dependencies) {
        return new RenderResult(manifests, failure, message, dependencies);
    }

    /**
     * Whether manifests were rendered.
     *
     * @return {@code true} without failure
     */
    public boolean successful() {
        return failure == null;
    }

    /** Why nothing was rendered. */
    public enum Failure {

        /** No rendering tool is available on this computer. */
        NOT_AVAILABLE,

        /** The tool reported an error of the chart or its values. */
        FAILED,

        /** The tool did not finish in time. */
        TIMEOUT
    }

    /**
     * A chart another chart depends on.
     *
     * @param name       name of the chart
     * @param version    the version or range asked for; empty if none
     * @param repository where it comes from; empty if not named
     */
    public record Dependency(String name, String version, String repository) {

        /**
         * Validates and copies.
         *
         * @param name       not blank
         * @param version    {@code null} becomes empty
         * @param repository {@code null} becomes empty
         */
        public Dependency {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("a dependency needs a name");
            }
            version = version == null ? "" : version;
            repository = repository == null ? "" : repository;
        }
    }
}
