package com.example.shop.adapter.in;

import com.example.acme.AcmeRoute;
import com.example.acme.AcmeService;
import com.example.shop.domain.Order;
import com.example.shop.domain.OrderId;

/**
 * Inbound adapter on the company library: places and reads orders.
 */
@AcmeService("/orders")
public class OrderRoutes {

    /**
     * Places an order.
     *
     * @param amount amount in cents
     * @return the order
     */
    @AcmeRoute("place")
    public Order place(final long amount) {
        return new Order(new OrderId("1"), amount);
    }

    /**
     * Reads an order.
     *
     * @param id identity
     * @return the order
     */
    @AcmeRoute(value = "{id}", method = "GET")
    public Order read(final String id) {
        return new Order(new OrderId(id), 0);
    }
}
