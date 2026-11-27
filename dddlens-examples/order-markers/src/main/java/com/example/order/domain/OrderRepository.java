package com.example.order.domain;

import io.domainlifecycles.domain.types.Repository;
import java.util.List;

/**
 * Stores orders.
 */
public interface OrderRepository extends Repository<OrderId, Order> {

    /**
     * Finds the orders of a customer.
     *
     * @param customer the customer
     * @return the orders
     */
    List<Order> findByCustomer(String customer);

    /**
     * Saves an order.
     *
     * @param order the order
     */
    void save(Order order);
}
