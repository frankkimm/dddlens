package com.example.orders.messaging;

import org.springframework.jms.core.JmsTemplate;

/**
 * Sends events of the orders: to a fixed queue and to one that is only known at run time.
 */
public class OrderEventsPublisher {

    private static final String PLACED = "orders.placed";

    private final JmsTemplate jms;

    /**
     * Creates the publisher.
     *
     * @param jms the template
     */
    public OrderEventsPublisher(final JmsTemplate jms) {
        this.jms = jms;
    }

    /**
     * Announces a placed order.
     *
     * @param order identity of the order
     */
    public void placed(final long order) {
        jms.convertAndSend(PLACED, "order " + order);
    }

    /**
     * Sends an event to a queue given by the caller.
     *
     * @param destination name of the queue
     * @param event       the event
     */
    public void forward(final String destination, final String event) {
        jms.convertAndSend(destination, event);
    }
}
