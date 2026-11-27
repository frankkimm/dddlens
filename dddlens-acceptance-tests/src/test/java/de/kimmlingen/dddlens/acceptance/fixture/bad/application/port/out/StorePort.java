package de.kimmlingen.dddlens.acceptance.fixture.bad.application.port.out;

/**
 * Architecture fixture: an outbound port.
 */
public interface StorePort {

    /**
     * Stores it.
     *
     * @param thing the thing
     */
    void store(de.kimmlingen.dddlens.acceptance.fixture.bad.domain.Thing thing);
}
