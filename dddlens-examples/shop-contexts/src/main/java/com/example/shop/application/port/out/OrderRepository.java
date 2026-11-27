package com.example.shop.application.port.out;

import com.example.shop.domain.Order;
import com.example.shop.domain.OrderId;

/**
 * Stores orders.
 */
public interface OrderRepository {

    /**
     * Saves an order.
     *
     * @param order the order
     */
    void save(Order order);

    /**
     * Finds an order.
     *
     * @param id identity
     * @return the order
     */
    Order find(OrderId id);
}
