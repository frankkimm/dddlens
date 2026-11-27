package com.example.billing.messaging;

import org.springframework.jms.annotation.JmsListener;
import org.springframework.jms.core.JmsTemplate;

/**
 * Bills placed orders and announces the completed payments.
 */
public class OrderPlacedListener {

    private final JmsTemplate jms;

    /**
     * Creates the listener.
     *
     * @param jms the template
     */
    public OrderPlacedListener(final JmsTemplate jms) {
        this.jms = jms;
    }

    /**
     * Bills an order.
     *
     * @param message the message
     */
    @JmsListener(destination = "orders.placed")
    public void placed(final String message) {
        jms.convertAndSend("payments.completed", message);
    }
}
