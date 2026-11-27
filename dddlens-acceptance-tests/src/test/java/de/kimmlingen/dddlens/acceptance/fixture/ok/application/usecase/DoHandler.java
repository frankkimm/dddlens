package de.kimmlingen.dddlens.acceptance.fixture.ok.application.usecase;

/**
 * Architecture fixture: a handler.
 */
public class DoHandler implements de.kimmlingen.dddlens.acceptance.fixture.ok.application.port.in.DoUseCase {

    private final de.kimmlingen.dddlens.acceptance.fixture.ok.application.service.HelpService service;

    /**
     * Creates the handler.
     *
     * @param service the service
     */
    public DoHandler(final de.kimmlingen.dddlens.acceptance.fixture.ok.application.service.HelpService service) {
        this.service = service;
    }

    @Override
    public void execute(final de.kimmlingen.dddlens.acceptance.fixture.ok.domain.Thing thing) {
        service.help(thing);
    }
}
