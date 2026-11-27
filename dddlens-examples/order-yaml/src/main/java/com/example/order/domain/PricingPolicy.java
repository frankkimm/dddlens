package com.example.order.domain;


/**
 * Calculates the price of an order.
 */
public class PricingPolicy {

    /**
     * Returns the price of an order.
     *
     * @param order the order
     * @return the price
     */
    public Money priceOf(final Order order) {
        return order.total();
    }
}
