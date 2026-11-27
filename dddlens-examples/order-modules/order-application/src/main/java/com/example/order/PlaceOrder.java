package com.example.order;

/**
 * Places an order.
 */
public interface PlaceOrder {

    /**
     * Places an order with one line.
     *
     * @param product the product
     * @param amount  the amount in cent
     * @return the identity of the order
     */
    OrderId place(String product, long amount);
}
