package de.kimmlingen.dddlens.acceptance.fixture.bad.application.usecase;

/**
 * Architecture fixture: breaks: handlers depend on no other handler and no other use case.
 */
public class ChainingHandler {

    private de.kimmlingen.dddlens.acceptance.fixture.bad.application.usecase.DoHandler other;

    private de.kimmlingen.dddlens.acceptance.fixture.bad.application.port.in.DoUseCase useCase;
}
