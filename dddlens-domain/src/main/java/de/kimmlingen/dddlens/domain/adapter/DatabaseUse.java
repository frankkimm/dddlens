package de.kimmlingen.dddlens.domain.adapter;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * How an application accesses its database.
 *
 * @param access   kinds of access found, sorted
 * @param evidence examples of the types that show the access: persistence types, repositories, mappers; sorted
 */
public record DatabaseUse(SortedSet<Access> access, List<TypeRef> evidence) {

    /**
     * Validates and copies the components.
     *
     * @param access   kinds of access; not empty
     * @param evidence examples; {@code null} becomes empty
     */
    public DatabaseUse {
        if (access == null || access.isEmpty()) {
            throw new IllegalArgumentException("a database use needs at least one kind of access");
        }
        access = Collections.unmodifiableSortedSet(new TreeSet<>(access));
        evidence = evidence == null ? List.of() : evidence.stream().distinct().sorted().toList();
    }

    /**
     * The kinds of access as text, e.g. {@code JPA, Spring Data}.
     *
     * @return the names joined with a comma
     */
    public String accessText() {
        return access.stream().map(Access::title).collect(Collectors.joining(", "));
    }

    /**
     * Kind of access to a database.
     */
    public enum Access {

        /** Persistence types of the Jakarta (or Java) Persistence API. */
        JPA("JPA"),

        /** Repositories of Spring Data. */
        SPRING_DATA("Spring Data"),

        /** Repositories or entities of Quarkus Panache. */
        PANACHE("Panache"),

        /** Mappers of MyBatis. */
        MYBATIS("MyBatis");

        private final String title;

        Access(final String title) {
            this.title = title;
        }

        /**
         * Name for diagrams and reports.
         *
         * @return the name, e.g. {@code Spring Data}
         */
        public String title() {
            return title;
        }

        /**
         * Name for exports.
         *
         * @return the name in kebab case, e.g. {@code spring-data}
         */
        public String label() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }
    }
}
