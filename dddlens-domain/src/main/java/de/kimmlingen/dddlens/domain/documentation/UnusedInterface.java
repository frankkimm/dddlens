package de.kimmlingen.dddlens.domain.documentation;

import java.util.Objects;

/**
 * An interface an analysed application offers without a known consumer in the system.
 *
 * @param application the offering application
 * @param name        the interface: qualified type, path of endpoints or name of a received channel
 * @param certainty   whether no relation reaches it, or a declared relation names no interface of the application
 */
public record UnusedInterface(String application, String name, Certainty certainty)
        implements Comparable<UnusedInterface> {

    /**
     * How sure it is that the interface has no consumer.
     */
    public enum Certainty {

        /** No relation of the system reaches the interface. */
        UNUSED,
        /** A declared relation reaches the application but names no interface: the consumer is undetermined. */
        CONSUMER_UNDETERMINED
    }

    /**
     * Validates the components.
     *
     * @param application application; required
     * @param name        interface; required
     * @param certainty   certainty; required
     */
    public UnusedInterface {
        Objects.requireNonNull(application, "application");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(certainty, "certainty");
    }

    @Override
    public int compareTo(final UnusedInterface other) {
        final int byApplication = application.compareTo(other.application);
        return byApplication != 0 ? byApplication : name.compareTo(other.name);
    }
}
