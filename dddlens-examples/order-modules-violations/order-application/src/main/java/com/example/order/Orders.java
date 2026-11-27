package com.example.order;

/**
 * Stores orders.
 */
public interface Orders {

    /**
     * Stores an order.
     *
     * @param order the order
     */
    void save(Order order);
}
