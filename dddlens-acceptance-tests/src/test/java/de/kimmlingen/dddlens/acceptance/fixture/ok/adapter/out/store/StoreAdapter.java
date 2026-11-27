package de.kimmlingen.dddlens.acceptance.fixture.ok.adapter.out.store;

/**
 * Architecture fixture: a secondary adapter.
 */
public class StoreAdapter implements de.kimmlingen.dddlens.acceptance.fixture.ok.application.port.out.StorePort {

    @Override
    public void store(final de.kimmlingen.dddlens.acceptance.fixture.ok.domain.Thing thing) {
        thing.name();
    }
}
