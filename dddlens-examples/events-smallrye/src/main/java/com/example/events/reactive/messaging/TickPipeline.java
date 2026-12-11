package com.example.events.reactive.messaging;

import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.eclipse.microprofile.reactive.messaging.Outgoing;

/**
 * Connects two of its methods over the channel ticks; without connector it stays inside the application.
 */
public class TickPipeline {

    /**
     * Produces a tick.
     *
     * @return the tick
     */
    @Outgoing("ticks")
    public String produce() {
        return "tick";
    }

    /**
     * Consumes a tick.
     *
     * @param tick the tick
     */
    @Incoming("ticks")
    public void consume(final String tick) {
        // Nothing runs.
    }
}
