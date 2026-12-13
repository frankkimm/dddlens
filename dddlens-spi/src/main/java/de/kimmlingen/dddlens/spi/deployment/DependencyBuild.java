package de.kimmlingen.dddlens.spi.deployment;

import java.util.Locale;
import java.util.Objects;

/**
 * The outcome of fetching the charts a chart depends on into its folder {@code charts/}, as {@code helm dependency
 * build} does. Fetching contacts the repositories the chart names, with the configuration of Helm of the user. An
 * error is a result, not an exception.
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
     * Fetching failed; the message of the tool tells why: a repository out of reach, a login it asks for, a chart or
     * version it does not know, or anything else.
     *
     * @param message the message of the tool
     * @return the outcome with the reason read from the message
     */
    public static DependencyBuild failed(final String message) {
        final String text = message == null ? "" : message.toLowerCase(Locale.ROOT);
        final Outcome outcome;
        if (text.contains("401") || text.contains("403") || text.contains("unauthorized")
            || text.contains("authentication") || text.contains("forbidden") || text.contains("credentials")) {
            outcome = Outcome.UNAUTHORIZED;
        } else if (text.contains("no such host") || text.contains("connection refused") || text.contains("dial tcp")
            || text.contains("i/o timeout") || text.contains("network is unreachable") || text.contains("lookup ")
            || text.contains("could not find protocol handler") || text.contains("tls handshake")) {
            outcome = Outcome.UNREACHABLE;
        } else if (text.contains("not found") || text.contains("no chart name found")
            || text.contains("can't get a valid version") || text.contains("no chart version found")
            || text.contains("404")) {
            outcome = Outcome.UNKNOWN_CHART;
        } else {
            outcome = Outcome.FAILED;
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
