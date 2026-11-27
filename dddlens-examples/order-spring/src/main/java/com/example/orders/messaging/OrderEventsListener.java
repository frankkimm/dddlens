package com.example.orders.messaging;

import org.springframework.jms.annotation.JmsListener;

/**
 * Receives the results of the payments.
 */
public class OrderEventsListener {

    /**
     * Marks an order as paid.
     *
     * @param message the message
     */
    @JmsListener(destination = "payments.completed")
    public void paid(final String message) {
        // Nothing runs.
    }
}
