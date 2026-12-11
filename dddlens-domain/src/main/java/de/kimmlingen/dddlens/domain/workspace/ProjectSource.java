package de.kimmlingen.dddlens.domain.workspace;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Where the project of an application lies and which facts dddlens reads from it.
 *
 * @param directory    absolute project directory, or {@code null}; not together with a repository
 * @param repository   repository that dddlens fetches, or {@code null}
 * @param subdirectory folder of the project inside the fetched copy, relative; only with a repository, or
 *                     {@code null} for the root of the copy
 * @param selection    facts from classes, sources or chosen automatically
 * @param excluded     modules of the project, by artifact, that are neither analysed nor on the class path, e.g. a
 *                     module for local experiments
 * @param fixed        with a directory: the state of its repository that runs analyse, in a copy of its own;
 *                     {@code null} for the directory as it is
 */
public record ProjectSource(Path directory, RepositorySource repository, Path subdirectory,
        SourceSelection selection, List<String> excluded, FixedState fixed) {

    /** No project: artifacts come from the repository as before, chosen automatically. */
    public static final ProjectSource NONE = new ProjectSource(null, null, null, SourceSelection.AUTO);

    /**
     * Checks the combination of directory, repository and selection.
     *
     * @param directory    absolute directory or {@code null}
     * @param repository   repository or {@code null}
     * @param subdirectory relative folder inside the copy or {@code null}; must not leave the copy
     * @param selection    selection; {@code null} counts as {@link SourceSelection#AUTO}
     * @param excluded     artifacts of excluded modules; {@code null} becomes empty
     * @param fixed        fixed state of the directory or {@code null}; needs a directory
     */
    public ProjectSource {
        selection = selection == null ? SourceSelection.AUTO : selection;
        excluded = excluded == null ? List.of() : excluded.stream().map(String::strip).filter(name -> !name.isEmpty())
            .toList();
        if (fixed != null && directory == null) {
            throw new IllegalArgumentException("a fixed state needs a project directory");
        }
        if (directory != null && repository != null) {
            throw new IllegalArgumentException("a project comes either from a directory or from a repository");
        }
        if (directory != null) {
            if (!directory.isAbsolute()) {
                throw new IllegalArgumentException("project directory must be absolute: " + directory);
            }
            directory = directory.normalize();
        }
        if (subdirectory != null) {
            if (repository == null) {
                throw new IllegalArgumentException("a folder inside the copy needs a repository");
            }
            final Path normal = subdirectory.normalize();
            if (normal.isAbsolute() || normal.startsWith("..")) {
                throw new IllegalArgumentException("directory " + subdirectory
                    + " must lie inside the copy of the repository");
            }
            subdirectory = normal.toString().isEmpty() ? null : normal;
        }
    }

    /**
     * Creates a project source without excluded modules.
     *
     * @param directory    absolute directory or {@code null}
     * @param repository   repository or {@code null}
     * @param subdirectory relative folder inside the copy or {@code null}
     * @param selection    selection; {@code null} counts as {@link SourceSelection#AUTO}
     */
    public ProjectSource(final Path directory, final RepositorySource repository, final Path subdirectory,
            final SourceSelection selection) {
        this(directory, repository, subdirectory, selection, List.of(), null);
    }

    /**
     * Creates a project source without fixed state.
     *
     * @param directory    absolute directory or {@code null}
     * @param repository   repository or {@code null}
     * @param subdirectory relative folder inside the copy or {@code null}
     * @param selection    selection; {@code null} counts as {@link SourceSelection#AUTO}
     * @param excluded     artifacts of excluded modules; {@code null} becomes empty
     */
    public ProjectSource(final Path directory, final RepositorySource repository, final Path subdirectory,
            final SourceSelection selection, final List<String> excluded) {
        this(directory, repository, subdirectory, selection, excluded, null);
    }

    /**
     * The same project with the directory moved to a copy of a state, e.g. for a fixed state or a comparison of two
     * states: no repository, no fixed state any more.
     *
     * @param copy the directory of the project inside the copy
     * @return the project in the copy
     */
    public ProjectSource inCopy(final Path copy) {
        return new ProjectSource(copy, null, null, selection, excluded, null);
    }

    /**
     * Tells whether a module of the project is excluded.
     *
     * @param artifactId the artifact of the module
     * @return {@code true} if it is neither analysed nor on the class path
     */
    public boolean excludes(final String artifactId) {
        return excluded.contains(artifactId);
    }

    /**
     * Whether a project directory or a repository is known.
     *
     * @return {@code true} with a project
     */
    public boolean hasProject() {
        return directory != null || repository != null;
    }

    /**
     * Project directory of the application.
     *
     * @param checkouts folder for fetched repositories
     * @return the directory, or empty without a project
     */
    public Optional<Path> projectDirectory(final Path checkouts) {
        if (repository != null) {
            final Path copy = checkouts.resolve(repository.checkoutPath());
            return Optional.of(subdirectory == null ? copy : copy.resolve(subdirectory).normalize());
        }
        return Optional.ofNullable(directory);
    }

    /**
     * Copy of the fixed state of a project directory: a run analyses it there whenever the project directory itself
     * stands at another state.
     *
     * @param checkouts folder for fetched repositories
     * @return the folder of the copy, or empty without a fixed state of a project directory
     */
    public Optional<Path> fixedCopy(final Path checkouts) {
        if (fixed == null || fixed.commit() == null || directory == null || checkouts == null) {
            return Optional.empty();
        }
        return Optional.of(checkouts.resolve(RepositorySource.state(directory, fixed.commit(), fixed.tag())
            .checkoutPath()));
    }
}
