package de.kimmlingen.dddlens.acceptance.fixture.bad.application.port.in;

/**
 * Architecture fixture: breaks: use cases have exactly one method execute.
 */
public interface TwoMethodsUseCase {

    /**
     * First method.
     */
    void execute();

    /**
     * Second method.
     */
    void more();
}
