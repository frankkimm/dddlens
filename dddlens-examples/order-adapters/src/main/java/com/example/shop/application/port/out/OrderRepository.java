package com.example.shop.application.port.out;

import com.example.shop.domain.Order;

/**
 * Stores orders.
 */
public interface OrderRepository {

    /**
     * Stores an order.
     *
     * @param order the order
     */
    void save(Order order);
}
