package com.example.smoke;

import com.example.acme.AcmeRoute;
import com.example.acme.AcmeService;

/**
 * Inbound adapter on the invented company library.
 */
@AcmeService("/orders")
public class OrderRoutes {

    /**
     * Places an order.
     *
     * @return the identity
     */
    @AcmeRoute("place")
    public OrderId place() {
        return new OrderId("1");
    }
}
