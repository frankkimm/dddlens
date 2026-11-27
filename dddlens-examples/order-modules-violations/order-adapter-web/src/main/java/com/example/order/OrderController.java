package com.example.order;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST interface of the orders.
 */
@RestController
@RequestMapping("/orders")
public class OrderController {

    private final PlaceOrder placeOrder;

    /**
     * Creates the controller.
     *
     * @param placeOrder the use case
     */
    public OrderController(final PlaceOrder placeOrder) {
        this.placeOrder = placeOrder;
    }

    /**
     * Places an order.
     *
     * @param product the product
     * @param amount  the amount in cent
     * @return the number of the order
     */
    @PostMapping
    public long place(final String product, final long amount) {
        return placeOrder.place(product, amount).value();
    }
}
