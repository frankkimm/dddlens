package de.kimmlingen.dddlens.acceptance.fixture.bad.domain;

/**
 * Architecture fixture: breaks: domain depends only on the JDK.
 */
public class DomainUsingService {

    private de.kimmlingen.dddlens.acceptance.fixture.bad.application.service.HelpService service;
}
