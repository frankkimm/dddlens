package de.kimmlingen.dddlens.application.correction.model;

import java.util.List;
import java.util.Objects;

/**
 * A change of the rules or parts of an application as the browser sends it, for a preview or to save it.
 *
 * @param application name of the application
 * @param kind        what is changed
 * @param index       position of the rule to change or remove, from 0; ignored for the other kinds
 * @param rule        the new rule for {@code ADD_RULE} and {@code CHANGE_RULE}; {@code null} otherwise
 * @param part        name of the part to change or remove; {@code null} otherwise
 * @param newPart     the part afterwards for {@code ADD_PART} and {@code CHANGE_PART}; {@code null} otherwise
 * @param fingerprint fingerprint of the configuration the user saw; {@code null} for a preview
 * @param adopted     {@code true} if a new rule adopts a proposal of the analysis
 */
public record RuleCommand(String application, Kind kind, int index, Rule rule, String part, Part newPart,
        String fingerprint, boolean adopted) {

    /**
     * Checks the values.
     *
     * @param application not {@code null}
     * @param kind        not {@code null}
     * @param index       any
     * @param rule        any
     * @param part        any
     * @param newPart     any
     * @param fingerprint any
     * @param adopted     any
     */
    public RuleCommand {
        Objects.requireNonNull(application, "application");
        Objects.requireNonNull(kind, "kind");
    }

    /** Kinds of changes. */
    public enum Kind {
        /** Add a rule. */
        ADD_RULE,
        /** Replace a rule. */
        CHANGE_RULE,
        /** Remove a rule. */
        REMOVE_RULE,
        /** Add a part. */
        ADD_PART,
        /** Rename a part or change its packages. */
        CHANGE_PART,
        /** Remove a part. */
        REMOVE_PART
    }

    /**
     * A rule as entered.
     *
     * @param id         identifier; empty for none
     * @param pattern    package pattern
     * @param kind       kind of type, e.g. {@code record}; empty for every kind
     * @param nameSuffix suffix of the name; empty for every name
     * @param supertype  supertype; empty for none
     * @param roles      names of the roles; empty with {@code ignore}
     * @param priority   priority
     * @param query      {@code true} for queries
     * @param ignore     {@code true} to exclude the matched types
     */
    public record Rule(String id, String pattern, String kind, String nameSuffix, String supertype, List<String> roles,
            int priority, boolean query, boolean ignore) {

        /**
         * Copies the roles.
         *
         * @param id         any
         * @param pattern    any
         * @param kind       any
         * @param nameSuffix any
         * @param supertype  any
         * @param roles      {@code null} becomes empty
         * @param priority   any
         * @param query      any
         * @param ignore     any
         */
        public Rule {
            roles = roles == null ? List.of() : List.copyOf(roles);
        }
    }

    /**
     * A part as entered.
     *
     * @param name        name
     * @param packages    package patterns
     * @param description description; empty for none
     * @param modules     Maven modules whose types belong to the part; empty for none
     * @param common      {@code true} for a common part (shared kernel)
     */
    public record Part(String name, List<String> packages, String description, List<String> modules,
            boolean common) {

        /**
         * Copies the lists.
         *
         * @param name        any
         * @param packages    {@code null} becomes empty
         * @param description any
         * @param modules     {@code null} becomes empty
         * @param common      any
         */
        public Part {
            packages = packages == null ? List.of() : List.copyOf(packages);
            modules = modules == null ? List.of() : List.copyOf(modules);
        }

        /**
         * Creates a part of packages.
         *
         * @param name        any
         * @param packages    {@code null} becomes empty
         * @param description any
         */
        public Part(final String name, final List<String> packages, final String description) {
            this(name, packages, description, null, false);
        }
    }
}
