package com.example.events.reactive.messaging;

import com.example.events.reactive.application.OrderService;
import org.eclipse.microprofile.reactive.messaging.Incoming;

/**
 * Receives the payments of orders.
 */
public class PaymentReceiver {

    private final OrderService orders;

    /**
     * Creates the receiver.
     *
     * @param orders the order service
     */
    public PaymentReceiver(final OrderService orders) {
        this.orders = orders;
    }

    /**
     * Receives a payment.
     *
     * @param order the paid order
     */
    @Incoming("payments")
    public void paid(final String order) {
        orders.paid(order);
    }
}
