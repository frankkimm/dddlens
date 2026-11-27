package de.kimmlingen.dddlens.acceptance.fixture.ok.bootstrap;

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
    public static de.kimmlingen.dddlens.acceptance.fixture.ok.application.port.in.DoUseCase doUseCase() {
        return new de.kimmlingen.dddlens.acceptance.fixture.ok.application.usecase.DoHandler(
            new de.kimmlingen.dddlens.acceptance.fixture.ok.application.service.HelpService(
                new de.kimmlingen.dddlens.acceptance.fixture.ok.adapter.out.store.StoreAdapter()));
    }
}
