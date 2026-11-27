package com.example.orders.application;

/**
 * Tells other systems about orders.
 */
public interface OrderEvents {

    /**
     * Tells that an order was placed.
     *
     * @param order key of the order
     */
    void placed(long order);
}
