package com.example.orders.domain;

import java.util.Objects;

/**
 * Order of a customer.
 *
 * @param id     identity
 * @param amount amount in cent
 */
public record Order(OrderId id, long amount) {

    /**
     * Validates the order.
     *
     * @param id     identity
     * @param amount amount in cent
     */
    public Order {
        Objects.requireNonNull(id, "id");
    }
}
