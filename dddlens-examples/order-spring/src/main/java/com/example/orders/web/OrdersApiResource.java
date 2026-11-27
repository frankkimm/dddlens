package com.example.orders.web;

import com.example.orders.api.OrdersApi;
import com.example.orders.application.OrderService;
import com.example.orders.domain.Order;
import com.example.orders.domain.OrderId;
import jakarta.ws.rs.Path;

/**
 * Implements the generated interface; its endpoints are offered once, through the interface.
 */
@Path("/v1/orders")
public class OrdersApiResource implements OrdersApi {

    private final OrderService orders;

    /**
     * Creates the resource.
     *
     * @param orders the use cases
     */
    public OrdersApiResource(final OrderService orders) {
        this.orders = orders;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public long amount(final long id) {
        return orders.find(new OrderId(id)).map(Order::amount).orElse(0L);
    }
}
