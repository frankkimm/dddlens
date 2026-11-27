package de.kimmlingen.dddlens.acceptance.fixture.bad.bootstrap;

/**
 * Architecture fixture: the composition root.
 */
public final class Wiring {

    private Wiring() {
    }

    /**
     * Wires the use case.
     *
     * @return the use case
     */
    public static de.kimmlingen.dddlens.acceptance.fixture.bad.application.port.in.DoUseCase doUseCase() {
        return new de.kimmlingen.dddlens.acceptance.fixture.bad.application.usecase.DoHandler(
            new de.kimmlingen.dddlens.acceptance.fixture.bad.application.service.HelpService(
                new de.kimmlingen.dddlens.acceptance.fixture.bad.adapter.out.store.StoreAdapter()));
    }
}
