package de.kimmlingen.dddlens.application.comparison.port.out;

import de.kimmlingen.dddlens.application.comparison.model.CodeStates;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Lists the states of a repository to choose from, without changing working copy, index or branch.
 */
public interface RepositoryStatesPort {

    /**
     * Lists what is checked out, the last commits on it, the branches and the tags.
     *
     * @param repository root of the working copy
     * @param commits    how many commits at most
     * @param names      how many branches and how many tags at most
     * @return the states
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *         {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_INPUT} if the repository cannot
     *         be read, e.g. before its first commit
     */
    CodeStates states(Path repository, int commits, int names);

    /**
     * Describes a commit.
     *
     * @param repository root of the working copy
     * @param commit     full commit
     * @return the commit with time and subject, named by its short form; empty if the repository has no such commit
     */
    Optional<CodeStates.CodeState> describe(Path repository, String commit);
}
