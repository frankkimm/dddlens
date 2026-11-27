package com.example.order.application;

/**
 * Places an order.
 */
public interface PlaceOrderUseCase {

    /**
     * Places an order.
     *
     * @param customer the customer
     */
    void execute(String customer);
}
