package com.example.orders.application;

import com.example.orders.domain.Order;
import com.example.orders.domain.OrderId;
import java.util.List;
import java.util.Optional;

/**
 * Use cases of the orders.
 */
public interface OrderService {

    /**
     * Finds an order.
     *
     * @param id identity
     * @return the order
     */
    Optional<Order> find(OrderId id);

    /**
     * Lists all orders.
     *
     * @return the orders
     */
    List<Order> all();

    /**
     * Places an order.
     *
     * @param amount amount in cent
     * @return the order
     */
    Order place(long amount);
}
