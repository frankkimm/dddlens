package org.eclipse.microprofile.reactive.messaging;

/**
 * Stand-in for the emitter of MicroProfile Reactive Messaging in the tests.
 *
 * @param <T> type of the payload
 */
public interface Emitter<T> {

    /**
     * Sends a payload.
     *
     * @param payload the payload
     * @return nothing
     */
    Object send(T payload);
}
