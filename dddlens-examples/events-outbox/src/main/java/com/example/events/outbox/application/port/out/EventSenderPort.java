package com.example.events.outbox.application.port.out;

/**
 * Sends events to the broker.
 */
public interface EventSenderPort {

    /**
     * Sends a serialized event.
     *
     * @param payload the event
     */
    void send(String payload);
}
