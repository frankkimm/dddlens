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
}
