package de.kimmlingen.dddlens.acceptance.fixture.ok.application.service;

/**
 * Architecture fixture: a service.
 */
public class HelpService {

    private final de.kimmlingen.dddlens.acceptance.fixture.ok.application.port.out.StorePort port;

    /**
     * Creates the service.
     *
     * @param port the port
     */
    public HelpService(final de.kimmlingen.dddlens.acceptance.fixture.ok.application.port.out.StorePort port) {
        this.port = port;
    }

    /**
     * Helps.
     *
     * @param thing the thing
     */
    public void help(final de.kimmlingen.dddlens.acceptance.fixture.ok.domain.Thing thing) {
        port.store(thing);
    }
}
