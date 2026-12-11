package de.kimmlingen.dddlens.adapter.out.java.libraries;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.spi.Extension;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Libraries of Java without an own recognition in dddlens: what they are (servlets, Hibernate, migrations and
 * database drivers, reactive messaging, HTTP libraries, dependency injection and Jakarta EE, Micronaut,
 * serialisation, mapping), which of them are technical frameworks, and the annotations by which CDI, EJB, picocli
 * and Maven plugins mark services and inbound interfaces.
 */
public class LibrariesTechnology implements JavaTechnology {

    /** Identifier of the technology. */
    public static final String ID = "java-libraries";

    /**
     * Creates the technology; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public LibrariesTechnology() {
        // nothing to prepare
    }

    @Override
    public Extension describe() {
        return Extension.builtInTechnology(ID, "java");
    }

    /**
     * Returns the serialising calls of Jackson (2 and 3), JSON-B and Gson.
     *
     * @return calls as internal name of the owner, {@code #} and method name
     */
    @Override
    public Set<String> serializers() {
        final Set<String> calls = new LinkedHashSet<>();
        for (final String jackson : List.of("com/fasterxml/jackson/databind/", "tools/jackson/databind/")) {
            for (final String owner : List.of("ObjectMapper", "ObjectWriter", "json/JsonMapper")) {
                calls.add(jackson + owner + "#writeValueAsString");
                calls.add(jackson + owner + "#writeValueAsBytes");
            }
        }
        calls.add("jakarta/json/bind/Jsonb#toJson");
        calls.add("javax/json/bind/Jsonb#toJson");
        calls.add("com/google/gson/Gson#toJson");
        return calls;
    }

    @Override
    public void hints(final TechnologyHints.Builder hints) {
        hints.library("jakarta.servlet", LibraryGroup.WEB).library("javax.servlet", LibraryGroup.WEB)
            .library("org.hibernate", LibraryGroup.PERSISTENCE).library("org.hibernate.orm", LibraryGroup.PERSISTENCE)
            .library("org.liquibase", LibraryGroup.PERSISTENCE).library("org.flywaydb", LibraryGroup.PERSISTENCE)
            .library("com.oracle.database", LibraryGroup.PERSISTENCE).library("org.postgresql", LibraryGroup.PERSISTENCE)
            .library("com.h2database", LibraryGroup.PERSISTENCE)
            .library("io.smallrye.reactive", LibraryGroup.MESSAGING)
            .library("com.squareup.okhttp3", LibraryGroup.HTTP_CLIENT)
            .library("org.apache.httpcomponents", LibraryGroup.HTTP_CLIENT)
            .library("jakarta.enterprise", LibraryGroup.FRAMEWORK).library("jakarta.inject", LibraryGroup.FRAMEWORK)
            .library("javax.inject", LibraryGroup.FRAMEWORK).library("jakarta.ejb", LibraryGroup.FRAMEWORK)
            .library("jakarta.platform", LibraryGroup.FRAMEWORK).library("javax:javaee-api", LibraryGroup.FRAMEWORK)
            .library("io.micronaut", LibraryGroup.FRAMEWORK)
            .library("com.fasterxml.jackson", LibraryGroup.SERIALIZATION)
            .library("tools.jackson", LibraryGroup.SERIALIZATION)
            .library("com.google.code.gson", LibraryGroup.SERIALIZATION)
            .library("org.modelmapper", LibraryGroup.MAPPING)
            .frameworks("jakarta.", "javax.inject.", "javax.enterprise.", "javax.validation.", "javax.ejb.",
                "io.micronaut.", "org.hibernate.", "com.fasterxml.jackson.")
            .services("jakarta.enterprise.context.ApplicationScoped", "javax.enterprise.context.ApplicationScoped",
                "jakarta.ejb.Stateless", "javax.ejb.Stateless")
            .inbound("picocli.CommandLine$Command", "org.apache.maven.plugins.annotations.Mojo")
            .persistenceLibrary("org.hibernate.", "hibernate")
            .persistenceLibrary("java.sql.", "jdbc");
    }
}
