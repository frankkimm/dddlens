package io.smallrye.reactive.messaging;

/**
 * Stand-in for the emitter of SmallRye Reactive Messaging in the tests.
 *
 * @param <T> type of the payload
 */
public interface MutinyEmitter<T> {

    /**
     * Sends a payload and waits.
     *
     * @param payload the payload
     */
    void sendAndAwait(T payload);
}
