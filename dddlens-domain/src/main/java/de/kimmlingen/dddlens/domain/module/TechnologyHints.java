package de.kimmlingen.dddlens.domain.module;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the technologies of a run tell dddlens about names it does not know itself: groups of libraries, packages of
 * technical frameworks, annotations that mark an inbound interface, a service or a persistence type, and packages
 * of persistence libraries. dddlens names no technology; these hints come from the technologies of the language.
 *
 * @param libraryGroups          prefixes of {@code groupId} or {@code groupId:artifactId} with their group
 * @param frameworkPackages      prefixes of packages of technical frameworks; a domain that refers to them is not
 *                               free of frameworks
 * @param inboundAnnotations     binary names of annotations that mark an inbound interface (web, command line, build
 *                               goal)
 * @param serviceAnnotations     binary names of annotations that mark a service class
 * @param persistencePackages    package prefixes of the annotations of persistence types
 * @param persistenceLibraries   package prefixes of persistence libraries with the identifier of their technology,
 *                               e.g. a prefix with {@code jpa}; a called type from them is a database access
 * @param markerPackages         package prefixes of libraries whose DDD markers count like those of the project
 * @param switchedOffLibraries   prefixes of {@code groupId} or {@code groupId:artifactId} of the libraries of
 *                               switched off technologies, with the identifier of the technology
 * @param technicalPackages      names of packages that hold technical types of a technology, e.g. generated ones;
 *                               the convention {@code technicalPackages} leaves them out of the analysis
 * @param managementPaths        path prefixes of management endpoints the technologies offer, e.g. health,
 *                               metrics or the interface description, each starting with a slash
 * @param httpAnnotations        binary names of the inbound annotations that make a class serve HTTP, a part of
 *                               {@code inboundAnnotations}
 * @param httpPackages           package prefixes of the types of HTTP technologies a class serving HTTP uses, e.g. for
 *                               its responses; they tell a class serving HTTP whose annotations sit on a missing
 *                               interface
 */
public record TechnologyHints(Map<String, LibraryGroup> libraryGroups, List<String> frameworkPackages,
        Set<String> inboundAnnotations, Set<String> serviceAnnotations, List<String> persistencePackages,
        Map<String, String> persistenceLibraries, List<String> markerPackages,
        Map<String, String> switchedOffLibraries, List<String> technicalPackages, List<String> managementPaths,
        Set<String> httpAnnotations, List<String> httpPackages) {

    /** No hints, e.g. for a run without technologies. */
    public static final TechnologyHints NONE = new TechnologyHints(null, null, null, null, null, null, null, null,
        null, null, null, null);

    /**
     * Copies the components.
     *
     * @param libraryGroups        groups; {@code null} becomes empty
     * @param frameworkPackages    framework packages; {@code null} becomes empty
     * @param inboundAnnotations   inbound annotations; {@code null} becomes empty
     * @param serviceAnnotations   service annotations; {@code null} becomes empty
     * @param persistencePackages  persistence packages; {@code null} becomes empty
     * @param persistenceLibraries persistence libraries; {@code null} becomes empty
     * @param markerPackages       packages of markers; {@code null} becomes empty
     * @param switchedOffLibraries libraries of switched off technologies; {@code null} becomes empty
     * @param technicalPackages    names of technical packages; {@code null} becomes empty
     * @param managementPaths      path prefixes of management endpoints; {@code null} becomes empty
     * @param httpAnnotations      annotations of classes serving HTTP; {@code null} becomes empty
     * @param httpPackages         packages of HTTP types; {@code null} becomes empty
     */
    public TechnologyHints {
        libraryGroups = Collections.unmodifiableMap(libraryGroups == null ? new LinkedHashMap<>()
            : new LinkedHashMap<>(libraryGroups));
        frameworkPackages = frameworkPackages == null ? List.of() : List.copyOf(frameworkPackages);
        inboundAnnotations = Collections.unmodifiableSet(inboundAnnotations == null ? new LinkedHashSet<>()
            : new LinkedHashSet<>(inboundAnnotations));
        serviceAnnotations = Collections.unmodifiableSet(serviceAnnotations == null ? new LinkedHashSet<>()
            : new LinkedHashSet<>(serviceAnnotations));
        persistencePackages = persistencePackages == null ? List.of() : List.copyOf(persistencePackages);
        persistenceLibraries = Collections.unmodifiableMap(persistenceLibraries == null ? new LinkedHashMap<>()
            : new LinkedHashMap<>(persistenceLibraries));
        markerPackages = markerPackages == null ? List.of() : List.copyOf(markerPackages);
        switchedOffLibraries = Collections.unmodifiableMap(switchedOffLibraries == null ? new LinkedHashMap<>()
            : new LinkedHashMap<>(switchedOffLibraries));
        technicalPackages = technicalPackages == null ? List.of() : List.copyOf(technicalPackages);
        managementPaths = managementPaths == null ? List.of() : List.copyOf(managementPaths);
        httpAnnotations = Collections.unmodifiableSet(httpAnnotations == null ? new LinkedHashSet<>()
            : new LinkedHashSet<>(httpAnnotations));
        httpPackages = httpPackages == null ? List.of() : List.copyOf(httpPackages);
    }

    /**
     * Returns the hints with the libraries of switched off technologies.
     *
     * @param libraries prefixes of {@code groupId} or {@code groupId:artifactId} with the identifier of the technology
     * @return the hints
     */
    public TechnologyHints withSwitchedOff(final Map<String, String> libraries) {
        return new TechnologyHints(libraryGroups, frameworkPackages, inboundAnnotations, serviceAnnotations,
            persistencePackages, persistenceLibraries, markerPackages, libraries, technicalPackages, managementPaths,
            httpAnnotations, httpPackages);
    }

    /**
     * Tells the switched off technology a library belongs to: the one of the longest matching prefix.
     *
     * @param groupId    group of the library
     * @param artifactId artifact of the library
     * @return the identifier of the technology; {@code null} if no switched off technology names the library
     */
    public String switchedOffTechnology(final String groupId, final String artifactId) {
        final String coordinate = groupId + ":" + artifactId;
        String best = null;
        for (final String prefix : switchedOffLibraries.keySet()) {
            if (LibraryGroups.matches(prefix, groupId, coordinate)
                && (best == null || prefix.length() > best.length())) {
                best = prefix;
            }
        }
        return best == null ? null : switchedOffLibraries.get(best);
    }

    /**
     * Tells whether a type lies in a package of a library whose DDD markers count.
     *
     * @param name binary name
     * @return {@code true} if it does
     */
    public boolean marker(final String name) {
        return markerPackages.stream().anyMatch(name::startsWith);
    }

    /**
     * Tells whether a type belongs to a technical framework.
     *
     * @param name binary name
     * @return {@code true} if it lies in a framework package
     */
    public boolean framework(final String name) {
        return frameworkPackages.stream().anyMatch(name::startsWith);
    }

    /**
     * Tells whether a type lies in a package of the annotations of persistence types.
     *
     * @param name binary name
     * @return {@code true} if it does
     */
    public boolean persistence(final String name) {
        return persistencePackages.stream().anyMatch(name::startsWith);
    }

    /**
     * Returns the persistence technology of a called type.
     *
     * @param name binary name of the type
     * @return the identifier of the technology of the longest matching prefix; {@code null} without one
     */
    public String persistenceLibrary(final String name) {
        String best = null;
        for (final String prefix : persistenceLibraries.keySet()) {
            if (name.startsWith(prefix) && (best == null || prefix.length() > best.length())) {
                best = prefix;
            }
        }
        return best == null ? null : persistenceLibraries.get(best);
    }

    /**
     * Collects the hints of several technologies.
     *
     * @return a builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Collects hints; later entries do not replace earlier ones.
     */
    public static final class Builder {

        private final Map<String, LibraryGroup> libraryGroups = new LinkedHashMap<>();
        private final Set<String> frameworkPackages = new LinkedHashSet<>();
        private final Set<String> inboundAnnotations = new LinkedHashSet<>();
        private final Set<String> serviceAnnotations = new LinkedHashSet<>();
        private final Set<String> persistencePackages = new LinkedHashSet<>();
        private final Map<String, String> persistenceLibraries = new LinkedHashMap<>();
        private final Set<String> markerPackages = new LinkedHashSet<>();
        private final Set<String> technicalPackages = new LinkedHashSet<>();
        private final Set<String> managementPaths = new LinkedHashSet<>();
        private final Set<String> httpAnnotations = new LinkedHashSet<>();
        private final Set<String> httpPackages = new LinkedHashSet<>();

        private Builder() {
        }

        /**
         * Adds path prefixes of management endpoints the technology offers, e.g. health checks or metrics.
         *
         * @param prefixes path prefixes starting with a slash, e.g. {@code /q/}
         * @return this builder
         */
        public Builder management(final String... prefixes) {
            managementPaths.addAll(List.of(prefixes));
            return this;
        }

        /**
         * Adds names of packages that hold technical types of the technology, e.g. generated ones.
         *
         * @param names names of packages, e.g. {@code generated}
         * @return this builder
         */
        public Builder technical(final String... names) {
            technicalPackages.addAll(List.of(names));
            return this;
        }

        /**
         * Adds packages of libraries whose DDD markers count like those of the project.
         *
         * @param prefixes package prefixes ending with a dot
         * @return this builder
         */
        public Builder markers(final String... prefixes) {
            markerPackages.addAll(List.of(prefixes));
            return this;
        }

        /**
         * Adds a group of libraries.
         *
         * @param prefix prefix of {@code groupId} or {@code groupId:artifactId}
         * @param group  the group
         * @return this builder
         */
        public Builder library(final String prefix, final LibraryGroup group) {
            libraryGroups.putIfAbsent(prefix, group);
            return this;
        }

        /**
         * Adds packages of technical frameworks.
         *
         * @param prefixes package prefixes ending with a dot
         * @return this builder
         */
        public Builder frameworks(final String... prefixes) {
            frameworkPackages.addAll(List.of(prefixes));
            return this;
        }

        /**
         * Adds annotations of inbound interfaces.
         *
         * @param names binary names
         * @return this builder
         */
        public Builder inbound(final String... names) {
            inboundAnnotations.addAll(List.of(names));
            return this;
        }

        /**
         * Adds annotations of inbound interfaces that make a class serve HTTP; they count as inbound annotations too.
         *
         * @param names binary names
         * @return this builder
         */
        public Builder http(final String... names) {
            httpAnnotations.addAll(List.of(names));
            inboundAnnotations.addAll(List.of(names));
            return this;
        }

        /**
         * Adds packages of the types of an HTTP technology, e.g. of its responses.
         *
         * @param prefixes package prefixes ending with a dot
         * @return this builder
         */
        public Builder httpPackages(final String... prefixes) {
            httpPackages.addAll(List.of(prefixes));
            return this;
        }

        /**
         * Adds annotations of service classes.
         *
         * @param names binary names
         * @return this builder
         */
        public Builder services(final String... names) {
            serviceAnnotations.addAll(List.of(names));
            return this;
        }

        /**
         * Adds packages of the annotations of persistence types.
         *
         * @param prefixes package prefixes ending with a dot
         * @return this builder
         */
        public Builder persistence(final String... prefixes) {
            persistencePackages.addAll(List.of(prefixes));
            return this;
        }

        /**
         * Adds a package of a persistence library.
         *
         * @param prefix     package prefix ending with a dot
         * @param technology identifier of the technology, e.g. {@code jpa}
         * @return this builder
         */
        public Builder persistenceLibrary(final String prefix, final String technology) {
            persistenceLibraries.putIfAbsent(prefix, technology);
            return this;
        }

        /**
         * Freezes the hints.
         *
         * @return the hints
         */
        public TechnologyHints build() {
            return new TechnologyHints(libraryGroups, List.copyOf(frameworkPackages), inboundAnnotations,
                serviceAnnotations, List.copyOf(persistencePackages), persistenceLibraries,
                List.copyOf(markerPackages), null, List.copyOf(technicalPackages), List.copyOf(managementPaths),
                httpAnnotations, List.copyOf(httpPackages));
        }
    }
}
