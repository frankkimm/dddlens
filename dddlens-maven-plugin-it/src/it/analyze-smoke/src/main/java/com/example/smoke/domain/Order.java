package com.example.smoke.domain;

/**
 * An order.
 */
public class Order {

    private final OrderId orderId;

    /**
     * Creates the order.
     *
     * @param orderId its identity
     */
    public Order(final OrderId orderId) {
        this.orderId = orderId;
    }

    /**
     * Identity of the order.
     *
     * @return the identity
     */
    public OrderId orderId() {
        return orderId;
    }
}
