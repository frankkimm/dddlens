package de.kimmlingen.dddlens.acceptance.fixture.bad.application.port.in;

/**
 * Architecture fixture: an inbound port.
 */
public interface DoUseCase {

    /**
     * Does it.
     *
     * @param thing the thing
     */
    void execute(de.kimmlingen.dddlens.acceptance.fixture.bad.domain.Thing thing);
}
