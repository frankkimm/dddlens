package de.kimmlingen.dddlens.domain.deployment;

import java.util.Objects;

/**
 * The outcome of fetching the charts a chart depends on into its folder {@code charts/}, as {@code helm dependency
 * build} does, as the extensions report it. Fetching contacts the repositories the chart names, with the
 * configuration of Helm of the user. An error is a result, not an exception.
 *
 * @param outcome what happened
 * @param message the message of the tool; empty if built
 */
public record DependencyBuild(Outcome outcome, String message) {

    /** Nothing to say: the extension does not fetch dependencies. */
    public static final DependencyBuild NOT_AVAILABLE = new DependencyBuild(Outcome.NOT_AVAILABLE, "");

    /**
     * Validates.
     *
     * @param outcome not {@code null}
     * @param message {@code null} becomes empty
     */
    public DependencyBuild {
        Objects.requireNonNull(outcome, "outcome");
        message = message == null ? "" : message.strip();
    }

    /**
     * The dependencies are in the folder of the chart.
     *
     * @return the outcome
     */
    public static DependencyBuild built() {
        return new DependencyBuild(Outcome.BUILT, "");
    }

    /**
     * Fetching failed.
     *
     * @param outcome why, not {@link Outcome#BUILT}
     * @param message the message of the tool
     * @return the outcome
     */
    public static DependencyBuild failed(final Outcome outcome, final String message) {
        if (outcome == Outcome.BUILT) {
            throw new IllegalArgumentException("a failure needs a reason other than built");
        }
        return new DependencyBuild(outcome, message);
    }

    /**
     * Whether the dependencies were fetched.
     *
     * @return {@code true} if built
     */
    public boolean successful() {
        return outcome == Outcome.BUILT;
    }

    /** What happened. */
    public enum Outcome {

        /** The dependencies are in the folder of the chart. */
        BUILT,

        /** No tool to fetch dependencies is available on this computer. */
        NOT_AVAILABLE,

        /** A repository the chart names cannot be reached, e.g. without network access. */
        UNREACHABLE,

        /** A repository asks for a login the configuration of Helm does not provide. */
        UNAUTHORIZED,

        /** A repository does not know the chart or the version the chart names. */
        UNKNOWN_CHART,

        /** Fetching did not finish in time. */
        TIMEOUT,

        /** Anything else; the message tells what. */
        FAILED
    }
}
