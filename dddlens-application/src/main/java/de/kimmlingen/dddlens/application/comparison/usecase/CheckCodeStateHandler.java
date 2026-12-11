package de.kimmlingen.dddlens.application.comparison.usecase;

import de.kimmlingen.dddlens.application.comparison.model.CodeStates;
import de.kimmlingen.dddlens.application.comparison.port.in.CheckCodeStateUseCase;
import de.kimmlingen.dddlens.application.comparison.port.out.RepositoryStatesPort;
import de.kimmlingen.dddlens.application.comparison.service.CodeStatesService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.workspace.Application;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Checks a state as typed the way a comparison resolves it, also a branch only on the remote, and describes the
 * commit it names.
 */
public class CheckCodeStateHandler implements CheckCodeStateUseCase {

    private final CodeStatesService states;

    private final RepositoryStatesPort repositories;

    /**
     * Creates the handler.
     *
     * @param states       states of the code
     * @param repositories reading the states of a repository
     */
    public CheckCodeStateHandler(final CodeStatesService states, final RepositoryStatesPort repositories) {
        this.states = Objects.requireNonNull(states, "states");
        this.repositories = Objects.requireNonNull(repositories, "repositories");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public CodeStates.Check execute(final CheckStateQuery query) {
        final Application application = states.application(query.workspaceFile(), query.application());
        final Path repository = states.repository(application);
        final String commit;
        try {
            commit = states.resolve(application, query.state());
        } catch (final DddlensException unknown) {
            return new CodeStates.Check(query.state(), null, unknown.getMessage());
        }
        return new CodeStates.Check(query.state(), repositories.describe(repository, commit)
            .orElseGet(() -> new CodeStates.CodeState(commit.substring(0, 8), commit, null, "", false)), null);
    }
}
