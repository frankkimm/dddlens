package de.kimmlingen.dddlens.adapter.out.java.spring;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaCode;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaField;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.spi.Extension;
import java.util.Optional;
import java.util.Set;

/**
 * The Spring Framework and Spring Boot as a whole: their libraries as framework, JDBC and ORM support as persistence,
 * access to the database through the JDBC support and services marked with {@code @Service}. Web, data access and
 * messaging of Spring are technologies of their own.
 */
public class SpringTechnology implements JavaTechnology {

    /** Identifier of the technology. */
    public static final String ID = "java-spring";

    /** The access through the JDBC support of Spring ({@code JdbcTemplate}, {@code NamedParameterJdbcTemplate} …). */
    public static final Access ACCESS = new Access("JDBC", "JDBC", 50);

    private static final String JDBC = "org.springframework.jdbc.";

    /**
     * Creates the technology; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public SpringTechnology() {
        // nothing to prepare
    }

    @Override
    public Extension describe() {
        return Extension.builtInTechnology(ID, "java");
    }

    /**
     * A type accesses the database through JDBC when it holds a template or client of the JDBC support of Spring in a
     * field, e.g. {@code NamedParameterJdbcTemplate}, or extends one of its support classes such as
     * {@code JdbcDaoSupport}.
     *
     * @param type the type
     * @param code the code around it
     * @return JDBC, or empty
     */
    @Override
    public Optional<Access> databaseAccess(final JavaType type, final JavaCode code) {
        final boolean holds = type.instanceFields().stream().anyMatch(field -> jdbc(field));
        final boolean extended = !holds && supertypes(type, code).stream()
            .anyMatch(supertype -> supertype.startsWith(JDBC));
        return holds || extended ? Optional.of(ACCESS) : Optional.empty();
    }

    /** Whether the field holds a type of the JDBC support; a field of a type missing on the class path does not. */
    private static boolean jdbc(final JavaField field) {
        try {
            return field.type().name().startsWith(JDBC);
        } catch (final RuntimeException e) {
            return false;
        }
    }

    /** The supertypes of the type; none if one of them is missing on the class path. */
    private static Set<String> supertypes(final JavaType type, final JavaCode code) {
        try {
            return code.allSupertypes(type);
        } catch (final RuntimeException e) {
            return Set.of();
        }
    }

    @Override
    public void hints(final TechnologyHints.Builder hints) {
        hints.library("org.springframework", LibraryGroup.FRAMEWORK)
            .library("org.springframework.boot", LibraryGroup.FRAMEWORK)
            .library("org.springframework:spring-jdbc", LibraryGroup.PERSISTENCE)
            .library("org.springframework:spring-orm", LibraryGroup.PERSISTENCE)
            .frameworks("org.springframework.")
            .services("org.springframework.stereotype.Service")
            .persistenceLibrary(JDBC, "jdbc")
            // Actuator and the interface descriptions of springdoc
            .management("/actuator", "/v3/api-docs", "/swagger-ui");
    }
}
