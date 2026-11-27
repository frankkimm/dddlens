package de.kimmlingen.dddlens.domain.module;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Tells the group of a library from its coordinate: a table of prefixes of {@code groupId} or
 * {@code groupId:artifactId}; the longest matching prefix wins.
 */
public final class LibraryGroups {

    private static final Map<String, LibraryGroup> DEFAULTS = new LinkedHashMap<>();

    static {
        DEFAULTS.put("org.springframework", LibraryGroup.FRAMEWORK);
        DEFAULTS.put("org.springframework:spring-web", LibraryGroup.WEB);
        DEFAULTS.put("org.springframework:spring-webmvc", LibraryGroup.WEB);
        DEFAULTS.put("org.springframework:spring-webflux", LibraryGroup.WEB);
        DEFAULTS.put("org.springframework.boot:spring-boot-starter-web", LibraryGroup.WEB);
        DEFAULTS.put("org.springframework.boot:spring-boot-starter-webflux", LibraryGroup.WEB);
        DEFAULTS.put("org.springframework.boot:spring-boot-starter-data-jpa", LibraryGroup.PERSISTENCE);
        DEFAULTS.put("org.springframework:spring-jdbc", LibraryGroup.PERSISTENCE);
        DEFAULTS.put("org.springframework:spring-orm", LibraryGroup.PERSISTENCE);
        DEFAULTS.put("org.springframework.data", LibraryGroup.PERSISTENCE);
        DEFAULTS.put("org.springframework:spring-jms", LibraryGroup.MESSAGING);
        DEFAULTS.put("org.springframework.kafka", LibraryGroup.MESSAGING);
        DEFAULTS.put("org.springframework.amqp", LibraryGroup.MESSAGING);
        DEFAULTS.put("org.springframework.cloud:spring-cloud-openfeign", LibraryGroup.HTTP_CLIENT);
        DEFAULTS.put("org.springframework.cloud:spring-cloud-starter-openfeign", LibraryGroup.HTTP_CLIENT);
        DEFAULTS.put("jakarta.ws.rs", LibraryGroup.WEB);
        DEFAULTS.put("javax.ws.rs", LibraryGroup.WEB);
        DEFAULTS.put("jakarta.servlet", LibraryGroup.WEB);
        DEFAULTS.put("javax.servlet", LibraryGroup.WEB);
        DEFAULTS.put("jakarta.persistence", LibraryGroup.PERSISTENCE);
        DEFAULTS.put("javax.persistence", LibraryGroup.PERSISTENCE);
        DEFAULTS.put("jakarta.transaction", LibraryGroup.PERSISTENCE);
        DEFAULTS.put("org.hibernate", LibraryGroup.PERSISTENCE);
        DEFAULTS.put("org.hibernate.orm", LibraryGroup.PERSISTENCE);
        DEFAULTS.put("org.liquibase", LibraryGroup.PERSISTENCE);
        DEFAULTS.put("org.flywaydb", LibraryGroup.PERSISTENCE);
        DEFAULTS.put("com.oracle.database", LibraryGroup.PERSISTENCE);
        DEFAULTS.put("org.postgresql", LibraryGroup.PERSISTENCE);
        DEFAULTS.put("com.h2database", LibraryGroup.PERSISTENCE);
        DEFAULTS.put("jakarta.jms", LibraryGroup.MESSAGING);
        DEFAULTS.put("javax.jms", LibraryGroup.MESSAGING);
        DEFAULTS.put("org.apache.kafka", LibraryGroup.MESSAGING);
        DEFAULTS.put("com.rabbitmq", LibraryGroup.MESSAGING);
        DEFAULTS.put("org.apache.activemq", LibraryGroup.MESSAGING);
        DEFAULTS.put("io.smallrye.reactive", LibraryGroup.MESSAGING);
        DEFAULTS.put("org.eclipse.microprofile.rest.client", LibraryGroup.HTTP_CLIENT);
        DEFAULTS.put("io.github.openfeign", LibraryGroup.HTTP_CLIENT);
        DEFAULTS.put("com.squareup.okhttp3", LibraryGroup.HTTP_CLIENT);
        DEFAULTS.put("org.apache.httpcomponents", LibraryGroup.HTTP_CLIENT);
        DEFAULTS.put("jakarta.enterprise", LibraryGroup.FRAMEWORK);
        DEFAULTS.put("jakarta.inject", LibraryGroup.FRAMEWORK);
        DEFAULTS.put("javax.inject", LibraryGroup.FRAMEWORK);
        DEFAULTS.put("jakarta.ejb", LibraryGroup.FRAMEWORK);
        DEFAULTS.put("jakarta.platform", LibraryGroup.FRAMEWORK);
        DEFAULTS.put("javax:javaee-api", LibraryGroup.FRAMEWORK);
        DEFAULTS.put("io.quarkus", LibraryGroup.FRAMEWORK);
        DEFAULTS.put("io.micronaut", LibraryGroup.FRAMEWORK);
        DEFAULTS.put("org.springframework.boot", LibraryGroup.FRAMEWORK);
        DEFAULTS.put("com.fasterxml.jackson", LibraryGroup.SERIALIZATION);
        DEFAULTS.put("tools.jackson", LibraryGroup.SERIALIZATION);
        DEFAULTS.put("com.google.code.gson", LibraryGroup.SERIALIZATION);
        DEFAULTS.put("org.mapstruct", LibraryGroup.MAPPING);
        DEFAULTS.put("org.modelmapper", LibraryGroup.MAPPING);
    }

    private final Map<String, LibraryGroup> prefixes;

    /**
     * Creates the table with further prefixes, which take precedence over the shipped ones.
     *
     * @param extra prefixes and their group; {@code null} for none
     */
    public LibraryGroups(final Map<String, LibraryGroup> extra) {
        this.prefixes = new LinkedHashMap<>(DEFAULTS);
        if (extra != null) {
            this.prefixes.putAll(extra);
        }
    }

    /**
     * Tells the group of a library.
     *
     * @param groupId    its group
     * @param artifactId its artifact
     * @return the group of the longest matching prefix, {@link LibraryGroup#OTHER} without one
     */
    public LibraryGroup group(final String groupId, final String artifactId) {
        final String coordinate = groupId + ":" + artifactId;
        String best = null;
        for (final String prefix : prefixes.keySet()) {
            if (matches(prefix, groupId, coordinate) && (best == null || prefix.length() > best.length())) {
                best = prefix;
            }
        }
        return best == null ? LibraryGroup.OTHER : prefixes.get(best);
    }

    /**
     * Tells whether a prefix matches a library: a group prefix matches the group and its subgroups, a prefix with
     * artifact the artifacts starting with it.
     */
    static boolean matches(final String prefix, final String groupId, final String coordinate) {
        if (prefix.contains(":")) {
            return coordinate.startsWith(prefix);
        }
        return groupId.equals(prefix) || groupId.startsWith(prefix + ".");
    }
}
