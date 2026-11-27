package com.example.orders.outbound;

import com.example.orders.application.OrderEvents;
import com.example.orders.messaging.OrderEventsPublisher;

/**
 * Sends the events of the orders through the publisher of the messaging.
 */
public class OrderEventsAdapter implements OrderEvents {

    private final OrderEventsPublisher publisher;

    /**
     * Creates the adapter.
     *
     * @param publisher publisher of the events
     */
    public OrderEventsAdapter(final OrderEventsPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void placed(final long order) {
        publisher.placed(order);
    }
}
