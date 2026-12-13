package de.kimmlingen.dddlens.application.workspace.model;

import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;

/**
 * Options of a workspace run.
 *
 * @param skipBuilds          {@code true} to run no build commands
 * @param verbose             {@code true} to pass the build output on line by line
 * @param defaultBuildTimeout time limit of builds without an own one
 * @param repository          where artifacts are resolved from
 * @param source              classes or sources for all applications, overriding the workspace file; {@code null}
 *                            to keep the choice of each application
 * @param checkouts           folder for fetched repositories, overriding the workspace file; {@code null} to keep it
 * @param fetch               {@code false} to use existing copies of repositories only, without network access
 * @param current             {@code true} to analyse what the project directories have checked out, also where the
 *                            workspace file fixes a state
 * @param images              {@code false} to render no images and leave those of earlier runs as they are
 * @param cache               {@code false} to render the images of process models again instead of taking them from
 *                            the cache of the user
 */
public record RunOptions(boolean skipBuilds, boolean verbose, Duration defaultBuildTimeout,
        RepositorySettings repository, SourceSelection source, Path checkouts, boolean fetch, boolean current,
        boolean images, boolean cache) {

    /** Time limit of a build without own or run-wide limit. */
    public static final Duration DEFAULT_BUILD_TIMEOUT = Duration.ofMinutes(30);

    /** Builds on, quiet, default time limit, user settings. */
    public static final RunOptions DEFAULT = new RunOptions(false, false, null, null);

    /**
     * Fills in defaults.
     *
     * @param skipBuilds          skip builds
     * @param verbose             verbose build output
     * @param defaultBuildTimeout positive time limit or {@code null} for {@link #DEFAULT_BUILD_TIMEOUT}
     * @param repository          repository settings or {@code null} for {@link RepositorySettings#DEFAULT}
     * @param source              selection or {@code null}
     * @param checkouts           folder or {@code null}; made absolute
     * @param fetch               whether repositories may be fetched
     * @param current             whether fixed states are passed over
     * @param images              whether images are rendered
     * @param cache               whether the cache of images is used
     */
    public RunOptions {
        defaultBuildTimeout = Objects.requireNonNullElse(defaultBuildTimeout, DEFAULT_BUILD_TIMEOUT);
        if (defaultBuildTimeout.isZero() || defaultBuildTimeout.isNegative()) {
            throw new IllegalArgumentException("build timeout must be positive: " + defaultBuildTimeout);
        }
        repository = Objects.requireNonNullElse(repository, RepositorySettings.DEFAULT);
        checkouts = checkouts == null ? null : checkouts.toAbsolutePath().normalize();
    }

    /**
     * Creates options that render the images.
     *
     * @param skipBuilds          skip builds
     * @param verbose             verbose build output
     * @param defaultBuildTimeout time limit or {@code null}
     * @param repository          repository settings or {@code null}
     * @param source              selection or {@code null}
     * @param checkouts           folder or {@code null}
     * @param fetch               whether repositories may be fetched
     * @param current             whether fixed states are passed over
     */
    public RunOptions(final boolean skipBuilds, final boolean verbose, final Duration defaultBuildTimeout,
            final RepositorySettings repository, final SourceSelection source, final Path checkouts,
            final boolean fetch, final boolean current) {
        this(skipBuilds, verbose, defaultBuildTimeout, repository, source, checkouts, fetch, current, true);
    }

    /**
     * Creates options that use the cache of images.
     *
     * @param skipBuilds          skip builds
     * @param verbose             verbose build output
     * @param defaultBuildTimeout time limit or {@code null}
     * @param repository          repository settings or {@code null}
     * @param source              selection or {@code null}
     * @param checkouts           folder or {@code null}
     * @param fetch               whether repositories may be fetched
     * @param current             whether fixed states are passed over
     * @param images              whether images are rendered
     */
    public RunOptions(final boolean skipBuilds, final boolean verbose, final Duration defaultBuildTimeout,
            final RepositorySettings repository, final SourceSelection source, final Path checkouts,
            final boolean fetch, final boolean current, final boolean images) {
        this(skipBuilds, verbose, defaultBuildTimeout, repository, source, checkouts, fetch, current, images, true);
    }

    /**
     * Creates options that keep the choices of the workspace file and may fetch repositories.
     *
     * @param skipBuilds          skip builds
     * @param verbose             verbose build output
     * @param defaultBuildTimeout time limit or {@code null}
     * @param repository          repository settings or {@code null}
     */
    public RunOptions(final boolean skipBuilds, final boolean verbose, final Duration defaultBuildTimeout,
            final RepositorySettings repository) {
        this(skipBuilds, verbose, defaultBuildTimeout, repository, null, null, true, false);
    }

    /**
     * Creates options that analyse the fixed states of the workspace file.
     *
     * @param skipBuilds          skip builds
     * @param verbose             verbose build output
     * @param defaultBuildTimeout time limit or {@code null}
     * @param repository          repository settings or {@code null}
     * @param source              selection or {@code null}
     * @param checkouts           folder or {@code null}
     * @param fetch               whether repositories may be fetched
     */
    public RunOptions(final boolean skipBuilds, final boolean verbose, final Duration defaultBuildTimeout,
            final RepositorySettings repository, final SourceSelection source, final Path checkouts,
            final boolean fetch) {
        this(skipBuilds, verbose, defaultBuildTimeout, repository, source, checkouts, fetch, false);
    }

    /**
     * The same options for what the project directories have checked out.
     *
     * @param value {@code true} to pass over fixed states
     * @return the options
     */
    public RunOptions withCurrent(final boolean value) {
        return new RunOptions(skipBuilds, verbose, defaultBuildTimeout, repository, source, checkouts, fetch, value,
            images, cache);
    }

    /**
     * The same options with or without images.
     *
     * @param value {@code false} to render no images
     * @return the options
     */
    public RunOptions withImages(final boolean value) {
        return new RunOptions(skipBuilds, verbose, defaultBuildTimeout, repository, source, checkouts, fetch, current,
            value, cache);
    }

    /**
     * The same options with or without the cache of images.
     *
     * @param value {@code false} to render the images of process models again
     * @return the options
     */
    public RunOptions withCache(final boolean value) {
        return new RunOptions(skipBuilds, verbose, defaultBuildTimeout, repository, source, checkouts, fetch, current,
            images, value);
    }
}
