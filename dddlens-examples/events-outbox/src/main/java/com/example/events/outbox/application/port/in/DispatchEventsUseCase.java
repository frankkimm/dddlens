package com.example.events.outbox.application.port.in;

/**
 * Sends the due entries of the outbox.
 */
public interface DispatchEventsUseCase {

    /**
     * Sends the due entries.
     */
    void execute();
}
