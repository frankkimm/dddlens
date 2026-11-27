package com.example.orders.application;

/**
 * Charges the payment of an order; served by the billing system.
 */
public interface Payments {

    /**
     * Charges an amount.
     *
     * @param amount the amount
     */
    void charge(long amount);
}
