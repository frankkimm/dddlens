package de.kimmlingen.dddlens.application.wizard.port.out;

import java.util.Optional;

/**
 * Asks a Git repository for its states without fetching it.
 */
public interface RemoteRepositoryPort {

    /**
     * Returns the commit the default branch of a repository points to.
     *
     * @param url the address
     * @return the full commit; empty if the repository does not answer
     */
    Optional<String> head(String url);

    /**
     * Resolves a branch, tag or commit of a repository to a fixed state.
     *
     * @param url the address
     * @param ref a branch, a tag or a full commit
     * @return a tag stays a tag, a branch becomes its commit, a full commit stays; empty if unknown
     */
    Optional<State> resolve(String url, String ref);

    /**
     * A fixed state of a repository.
     *
     * @param commit full commit; {@code null} for a tag
     * @param tag    tag; {@code null} for a commit
     */
    record State(String commit, String tag) {
    }
}
