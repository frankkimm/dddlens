package com.example.events.outbox.adapter.out.messaging;

import com.example.events.outbox.application.port.out.EventSenderPort;
import jakarta.jms.JMSContext;

/**
 * Sends the events to the queue customer.events.
 */
public class EventSenderAdapter implements EventSenderPort {

    private static final String QUEUE = "customer.events";

    private final JMSContext context;

    /**
     * Creates the adapter.
     *
     * @param context the connection to the broker
     */
    public EventSenderAdapter(final JMSContext context) {
        this.context = context;
    }

    @Override
    public void send(final String payload) {
        deliver(payload);
    }

    // the sending sits in a helper, as in adapters that send a batch in one transaction
    private void deliver(final String payload) {
        context.createProducer().send(context.createQueue(QUEUE), payload);
    }
}
