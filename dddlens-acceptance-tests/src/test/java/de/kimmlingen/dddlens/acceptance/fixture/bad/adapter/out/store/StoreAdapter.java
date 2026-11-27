package de.kimmlingen.dddlens.acceptance.fixture.bad.adapter.out.store;

/**
 * Architecture fixture: a secondary adapter.
 */
public class StoreAdapter implements de.kimmlingen.dddlens.acceptance.fixture.bad.application.port.out.StorePort {

    @Override
    public void store(final de.kimmlingen.dddlens.acceptance.fixture.bad.domain.Thing thing) {
        thing.name();
    }
}
