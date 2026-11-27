package com.example.shop.application.port.out;

import com.example.shop.application.model.OrderSummary;
import com.example.shop.domain.OrderId;
import java.util.Optional;

/**
 * Reads order summaries.
 */
public interface OrderQueryPort {

    /**
     * Finds the summary of an order.
     *
     * @param id identity of the order
     * @return the summary, if the order exists
     */
    Optional<OrderSummary> find(OrderId id);
}
