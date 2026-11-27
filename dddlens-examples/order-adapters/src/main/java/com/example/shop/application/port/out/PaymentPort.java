package com.example.shop.application.port.out;

import com.example.shop.domain.OrderId;

/**
 * Requests payments.
 */
public interface PaymentPort {

    /**
     * Requests the payment of an order.
     *
     * @param id       identity of the order
     * @param quantity charged quantity
     */
    void charge(OrderId id, int quantity);
}
