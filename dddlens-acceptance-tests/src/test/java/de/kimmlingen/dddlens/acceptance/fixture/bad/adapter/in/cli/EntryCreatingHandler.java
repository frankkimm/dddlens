package de.kimmlingen.dddlens.acceptance.fixture.bad.adapter.in.cli;

/**
 * Architecture fixture: breaks: only the composition root creates handlers.
 */
public class EntryCreatingHandler {

    private final Object handler = new de.kimmlingen.dddlens.acceptance.fixture.bad.application.usecase.DoHandler(null);
}
