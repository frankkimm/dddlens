package com.example.smoke.application.port.out;

import com.example.smoke.domain.Order;
import com.example.smoke.domain.OrderId;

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

    /**
     * Finds an order.
     *
     * @param id its identity
     * @return the order
     */
    Order find(OrderId id);
}
