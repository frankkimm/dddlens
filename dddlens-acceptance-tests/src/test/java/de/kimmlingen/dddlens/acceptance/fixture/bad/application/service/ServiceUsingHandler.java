package de.kimmlingen.dddlens.acceptance.fixture.bad.application.service;

/**
 * Architecture fixture: breaks: services do not depend on handlers.
 */
public class ServiceUsingHandler {

    private de.kimmlingen.dddlens.acceptance.fixture.bad.application.usecase.DoHandler handler;
}
