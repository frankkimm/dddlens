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

    /**
     * Tells whether an order is stored.
     *
     * @param id the identity of the order
     * @return {@code true} if it is stored
     */
    boolean exists(OrderId id);
}
