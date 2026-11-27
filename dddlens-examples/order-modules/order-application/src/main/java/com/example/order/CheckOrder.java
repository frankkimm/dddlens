package com.example.order;

/**
 * Tells whether an order exists.
 */
public interface CheckOrder {

    /**
     * Checks an order.
     *
     * @param number the number of the order
     * @return {@code true} if it exists
     */
    boolean exists(long number);
}
