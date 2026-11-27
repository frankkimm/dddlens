package de.kimmlingen.dddlens.acceptance.fixture.bad.adapter.in.cli;

/**
 * Architecture fixture: a primary adapter.
 */
public class CliEntry {

    private final de.kimmlingen.dddlens.acceptance.fixture.bad.application.port.in.DoUseCase useCase =
        de.kimmlingen.dddlens.acceptance.fixture.bad.bootstrap.Wiring.doUseCase();

    /**
     * Runs.
     *
     * @param name a name
     */
    public void run(final String name) {
        useCase.execute(new de.kimmlingen.dddlens.acceptance.fixture.bad.domain.Thing(name));
    }
}
