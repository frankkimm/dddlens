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
     * Kind of access to a database, named by the technology that recognised it; dddlens itself knows none.
     *
     * @param name  the name in upper case with underscores, e.g. {@code SPRING_DATA}
     * @param title name for diagrams and reports, e.g. {@code Spring Data}
     * @param rank  position among the kinds in texts and exports; lower comes first
     */
    public record Access(String name, String title, int rank) implements Comparable<Access> {

        /**
         * Checks the components.
         *
         * @param name  name; not blank
         * @param title title; {@code null} becomes the name
         * @param rank  position
         */
        public Access {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("a kind of database access needs a name");
            }
            title = title == null ? name : title;
        }

        /**
         * Name for exports.
         *
         * @return the name in kebab case, e.g. {@code spring-data}
         */
        public String label() {
            return name.toLowerCase(Locale.ROOT).replace('_', '-');
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public int compareTo(final Access other) {
            final int byRank = Integer.compare(rank, other.rank);
            return byRank != 0 ? byRank : name.compareTo(other.name);
        }

        /**
         * Returns the name.
         *
         * @return e.g. {@code SPRING_DATA}
         */
        @Override
        public String toString() {
            return name;
        }
    }
}
