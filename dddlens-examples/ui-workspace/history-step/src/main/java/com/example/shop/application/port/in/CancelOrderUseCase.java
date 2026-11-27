package com.example.shop.application.port.in;

import com.example.shop.domain.OrderId;

/**
 * Cancels an order; added in the third state of the history example.
 */
public interface CancelOrderUseCase {

    /**
     * Cancels an order.
     *
     * @param id the order
     */
    void execute(OrderId id);
}
