package de.kimmlingen.dddlens.application.workspace.port.out;

import de.kimmlingen.dddlens.application.workspace.model.CheckedOutRepository;
import de.kimmlingen.dddlens.domain.workspace.RepositorySource;
import java.nio.file.Path;
import java.time.Duration;

/**
 * Fetches repositories of a workspace into a folder of dddlens and keeps them at the requested state. Writing git
 * commands run only in that folder; the reading port of the architecture diff stays separate.
 */
public interface RepositoryCheckoutPort {

    /**
     * Makes sure that a copy of the repository is at the requested state.
     *
     * @param source    repository and state
     * @param checkouts folder for fetched repositories
     * @param fetch     {@code false} to use an existing copy only, without network access
     * @param timeout   time limit of fetching
     * @return the copy and its commit
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *         {@link de.kimmlingen.dddlens.application.error.DddlensException#FETCH_FAILED} if git is missing, the
     *         repository or state cannot be fetched or the copy is missing without fetching, and with
     *         {@link de.kimmlingen.dddlens.application.error.DddlensException#CHECKOUT_MODIFIED} if the copy has
     *         local changes
     */
    CheckedOutRepository checkout(RepositorySource source, Path checkouts, boolean fetch, Duration timeout);

    /**
     * Makes sure that a copy of a repository is at a branch, tag or commit, as deliveries name them. Each state gets
     * a copy of its own, so that several branches of one repository can be read in one run. A branch is resolved to
     * its commit when fetching; without fetching an existing copy of the state is used. Unlike
     * {@link #checkout(RepositorySource, Path, boolean, Duration)}, a state that cannot be fetched is a result, not
     * an exception.
     *
     * @param repository address or local path of the repository
     * @param ref        branch, tag or full commit
     * @param checkouts  folder for fetched repositories
     * @param fetch      {@code false} to use an existing copy only, without network access
     * @param timeout    time limit of fetching
     * @return the copy and its commit, or why there is none; the default fetches nothing
     */
    default de.kimmlingen.dddlens.application.deployment.model.FetchedState checkoutRef(final String repository,
            final String ref, final Path checkouts, final boolean fetch, final Duration timeout) {
        return de.kimmlingen.dddlens.application.deployment.model.FetchedState.missing(repository, ref,
            de.kimmlingen.dddlens.application.deployment.model.FetchedState.Status.FAILED,
            "fetching states of deliveries is not supported");
    }
}
