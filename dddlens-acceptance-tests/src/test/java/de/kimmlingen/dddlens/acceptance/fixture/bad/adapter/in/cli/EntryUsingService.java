package de.kimmlingen.dddlens.acceptance.fixture.bad.adapter.in.cli;

/**
 * Architecture fixture: breaks: primary adapters use only inbound ports.
 */
public class EntryUsingService {

    private de.kimmlingen.dddlens.acceptance.fixture.bad.application.service.HelpService service;
}
