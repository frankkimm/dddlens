package com.example.events.reactive.application;

import com.example.events.reactive.domain.Order;
import com.example.events.reactive.domain.OrderPlaced;

/**
 * Places orders and marks them as paid.
 */
public class OrderService {

    private final OrderEvents events;

    /**
     * Creates the service.
     *
     * @param events where orders are announced
     */
    public OrderService(final OrderEvents events) {
        this.events = events;
    }

    /**
     * Places an order.
     *
     * @param order the order
     */
    public void place(final Order order) {
        events.placed(new OrderPlaced(order.id()));
    }

    /**
     * Marks an order as paid.
     *
     * @param order identifier of the order
     */
    public void paid(final String order) {
        // Nothing runs.
    }
}
