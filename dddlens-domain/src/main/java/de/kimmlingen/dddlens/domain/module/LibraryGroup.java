package de.kimmlingen.dddlens.domain.module;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * Group of a library a module depends on. A domain module should use none but {@link #OTHER}.
 */
public enum LibraryGroup {

    /** Web frameworks and servers. */
    WEB,
    /** Persistence: JPA, Hibernate, Spring Data, JDBC drivers. */
    PERSISTENCE,
    /** Messaging: JMS, Kafka, AMQP. */
    MESSAGING,
    /** HTTP clients. */
    HTTP_CLIENT,
    /** Application frameworks and containers: Spring, Jakarta EE, Quarkus, Micronaut. */
    FRAMEWORK,
    /** Serialization, e.g. Jackson. */
    SERIALIZATION,
    /** Mapping, e.g. MapStruct. */
    MAPPING,
    /** Everything else, e.g. the JDK, jMolecules, Lombok, helper libraries. */
    OTHER;

    /**
     * Tells whether a domain module may not use a library of this group.
     *
     * @return {@code true} for every group but {@link #OTHER}
     */
    public boolean blockedInDomain() {
        return this != OTHER;
    }

    /**
     * Returns the name in configurations, e.g. {@code http-client}.
     *
     * @return the name
     */
    public String fileName() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /**
     * Finds a group by its name in configurations.
     *
     * @param name the name, e.g. {@code messaging}
     * @return the group, empty if unknown
     */
    public static Optional<LibraryGroup> ofFileName(final String name) {
        return Arrays.stream(values()).filter(group -> group.fileName().equals(name)).findFirst();
    }
}
