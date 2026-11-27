package com.example.order;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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

    private final CheckOrder checkOrder;

    /**
     * Creates the controller.
     *
     * @param placeOrder the use case that places orders
     * @param checkOrder the use case that checks orders
     */
    public OrderController(final PlaceOrder placeOrder, final CheckOrder checkOrder) {
        this.placeOrder = placeOrder;
        this.checkOrder = checkOrder;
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

    /**
     * Tells whether an order exists.
     *
     * @param number the number of the order
     * @return {@code true} if it exists
     */
    @GetMapping("/{number}")
    public boolean exists(@PathVariable final long number) {
        return checkOrder.exists(number);
    }
}
