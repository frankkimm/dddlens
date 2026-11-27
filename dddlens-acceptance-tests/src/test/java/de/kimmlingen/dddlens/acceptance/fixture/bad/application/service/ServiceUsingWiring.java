package de.kimmlingen.dddlens.acceptance.fixture.bad.application.service;

/**
 * Architecture fixture: breaks: only primary adapters use the composition root.
 */
public class ServiceUsingWiring {

    private final Object useCase = de.kimmlingen.dddlens.acceptance.fixture.bad.bootstrap.Wiring.doUseCase();
}
