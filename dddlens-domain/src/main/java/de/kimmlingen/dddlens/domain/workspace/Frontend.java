package de.kimmlingen.dddlens.domain.workspace;

import de.kimmlingen.dddlens.domain.api.PrefixMapping;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * A frontend of the workspace: its project directory, the descriptions of the interfaces it calls and which backend
 * serves which prefix of its addresses.
 *
 * @param name         name of the frontend
 * @param directory    the project directory, absolute; with a repository the folder inside its copy, relative (empty
 *                     for the root of the copy)
 * @param apis         the descriptions of the interfaces it calls
 * @param prefixes     which application serves which prefix
 * @param httpWrappers classes that wrap HTTP requests
 * @param repository   the repository dddlens fetches the frontend from at a fixed state; {@code null} for a local
 *                     directory
 * @param system       the system the frontend belongs to, or {@code null}
 */
public record Frontend(String name, Path directory, List<ApiSource> apis, List<PrefixMapping> prefixes,
        List<HttpWrapper> httpWrappers, RepositorySource repository, String system) {

    /**
     * Copies the lists.
     *
     * @param name         not blank
     * @param directory    not {@code null}
     * @param apis         {@code null} becomes empty
     * @param prefixes     {@code null} becomes empty
     * @param httpWrappers {@code null} becomes empty
     * @param repository   any
     * @param system       {@code null} or blank for none; same characters as the name of an application
     */
    public Frontend {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(directory, "directory");
        if (name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        system = SystemName.checked(system, "frontend " + name);
        apis = apis == null ? List.of() : List.copyOf(apis);
        prefixes = prefixes == null ? List.of() : List.copyOf(prefixes);
        httpWrappers = httpWrappers == null ? List.of() : List.copyOf(httpWrappers);
    }

    /**
     * A frontend in a local directory.
     *
     * @param name         not blank
     * @param directory    the project directory, absolute
     * @param apis         {@code null} becomes empty
     * @param prefixes     {@code null} becomes empty
     * @param httpWrappers {@code null} becomes empty
     */
    public Frontend(final String name, final Path directory, final List<ApiSource> apis,
            final List<PrefixMapping> prefixes, final List<HttpWrapper> httpWrappers) {
        this(name, directory, apis, prefixes, httpWrappers, null, null);
    }

    /**
     * A frontend without system.
     *
     * @param name         not blank
     * @param directory    the project directory
     * @param apis         {@code null} becomes empty
     * @param prefixes     {@code null} becomes empty
     * @param httpWrappers {@code null} becomes empty
     * @param repository   any
     */
    public Frontend(final String name, final Path directory, final List<ApiSource> apis,
            final List<PrefixMapping> prefixes, final List<HttpWrapper> httpWrappers,
            final RepositorySource repository) {
        this(name, directory, apis, prefixes, httpWrappers, repository, null);
    }

    /**
     * The same frontend in another directory, e.g. its project in the copy of its repository.
     *
     * @param folder the project directory, absolute
     * @return the frontend
     */
    public Frontend in(final Path folder) {
        return new Frontend(name, folder, apis, prefixes, httpWrappers, repository, system);
    }

    /**
     * The folder the frontend is read from: its directory, or for a frontend from a repository the directory within
     * the copy of its fixed state in the folder for copies.
     *
     * @param checkouts the folder for copies of the workspace
     * @return the project folder, normalised
     */
    public Path project(final Path checkouts) {
        return repository == null ? directory.normalize()
            : checkouts.resolve(repository.checkoutPath()).toAbsolutePath().resolve(directory).normalize();
    }
}
