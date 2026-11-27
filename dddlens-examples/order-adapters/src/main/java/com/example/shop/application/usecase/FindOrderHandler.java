package com.example.shop.application.usecase;

import com.example.shop.application.model.OrderSummary;
import com.example.shop.application.port.in.FindOrderQuery;
import com.example.shop.application.port.in.FindOrderUseCase;
import com.example.shop.application.port.out.OrderQueryPort;

/**
 * Finds an order.
 */
public class FindOrderHandler implements FindOrderUseCase {

    private final OrderQueryPort queries;

    /**
     * Creates the handler.
     *
     * @param queries order summaries
     */
    public FindOrderHandler(final OrderQueryPort queries) {
        this.queries = queries;
    }

    @Override
    public OrderSummary execute(final FindOrderQuery query) {
        return queries.find(query.id()).orElseThrow();
    }
}
