package com.example.shop.application.port.in;

import com.example.shop.domain.OrderId;

/**
 * Places an order.
 */
public interface PlaceOrderUseCase {

    /**
     * Places an order.
     *
     * @param command the command
     * @return identity of the new order
     */
    OrderId execute(PlaceOrderCommand command);
}
