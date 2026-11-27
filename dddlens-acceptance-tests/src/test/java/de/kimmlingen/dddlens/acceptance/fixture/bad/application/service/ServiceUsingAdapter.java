package de.kimmlingen.dddlens.acceptance.fixture.bad.application.service;

/**
 * Architecture fixture: breaks: application does not depend on adapters.
 */
public class ServiceUsingAdapter {

    private de.kimmlingen.dddlens.acceptance.fixture.bad.adapter.out.store.StoreAdapter adapter;
}
