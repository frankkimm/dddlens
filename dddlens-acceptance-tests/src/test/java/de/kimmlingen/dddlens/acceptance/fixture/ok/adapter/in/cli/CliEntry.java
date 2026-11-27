package de.kimmlingen.dddlens.acceptance.fixture.ok.adapter.in.cli;

/**
 * Architecture fixture: a primary adapter.
 */
public class CliEntry {

    private final de.kimmlingen.dddlens.acceptance.fixture.ok.application.port.in.DoUseCase useCase =
        de.kimmlingen.dddlens.acceptance.fixture.ok.bootstrap.Wiring.doUseCase();

    /**
     * Runs.
     *
     * @param name a name
     */
    public void run(final String name) {
        useCase.execute(new de.kimmlingen.dddlens.acceptance.fixture.ok.domain.Thing(name));
    }
}
