package com.example.shop.application;

import com.example.shop.application.port.out.OrderRepository;
import com.example.shop.domain.Order;
import com.example.shop.domain.OrderId;
import com.example.shop.domain.OrderLine;
import com.example.shop.domain.OrderLineId;
import java.util.UUID;

/**
 * Use cases of the orders.
 */
public class OrderService {

    private final OrderRepository orders;

    /**
     * Creates the service.
     *
     * @param orders stored orders
     */
    public OrderService(final OrderRepository orders) {
        this.orders = orders;
    }

    /**
     * Places an order.
     *
     * @param command the command
     * @return the identity of the order
     */
    public OrderId place(final PlaceOrderCommand command) {
        final Order order = new Order(new OrderId(UUID.randomUUID().toString()));
        order.add(new OrderLine(new OrderLineId("1"), command.product(), command.price()));
        orders.save(order);
        return order.id();
    }
}
