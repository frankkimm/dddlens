package de.kimmlingen.dddlens.application.comparison.usecase;

import de.kimmlingen.dddlens.application.comparison.model.CodeStates;
import de.kimmlingen.dddlens.application.comparison.port.in.LoadCodeStatesUseCase;
import de.kimmlingen.dddlens.application.comparison.port.out.RepositoryStatesPort;
import de.kimmlingen.dddlens.application.comparison.service.CodeStatesService;
import java.util.Objects;

/**
 * Lists the states of the code of an application to choose from: reads the repository of its project directory,
 * which must be the root of the repository as for a comparison.
 */
public class LoadCodeStatesHandler implements LoadCodeStatesUseCase {

    /** How many commits on the checked out branch are offered. */
    static final int COMMITS = 30;

    /** How many branches and how many tags are offered. */
    static final int NAMES = 100;

    private final CodeStatesService states;

    private final RepositoryStatesPort repositories;

    /**
     * Creates the handler.
     *
     * @param states       states of the code
     * @param repositories reading the states of a repository
     */
    public LoadCodeStatesHandler(final CodeStatesService states, final RepositoryStatesPort repositories) {
        this.states = Objects.requireNonNull(states, "states");
        this.repositories = Objects.requireNonNull(repositories, "repositories");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public CodeStates execute(final CodeStatesQuery query) {
        return repositories.states(states.repository(states.application(query.workspaceFile(), query.application())),
            COMMITS, NAMES);
    }
}
