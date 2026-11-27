package com.example.shop.application.port.in;

import com.example.shop.application.model.OrderSummary;

/**
 * Finds an order.
 */
public interface FindOrderUseCase {

    /**
     * Finds an order.
     *
     * @param query the query
     * @return the summary
     */
    OrderSummary execute(FindOrderQuery query);
}
