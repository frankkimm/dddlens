package de.kimmlingen.dddlens.acceptance.fixture.ok.application.port.out;

/**
 * Architecture fixture: an outbound port.
 */
public interface StorePort {

    /**
     * Stores it.
     *
     * @param thing the thing
     */
    void store(de.kimmlingen.dddlens.acceptance.fixture.ok.domain.Thing thing);
}
