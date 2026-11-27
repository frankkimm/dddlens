package com.example.shop.domain;

import com.example.shop.domain.common.Money;
import java.util.ArrayList;
import java.util.List;

/**
 * Order of a customer.
 */
public class Order {

    private final OrderId orderId;
    private final List<OrderLine> lines = new ArrayList<>();
    private Money total;

    /**
     * Creates an order.
     *
     * @param orderId identity
     */
    public Order(final OrderId orderId) {
        this.orderId = orderId;
    }

    /**
     * Returns the identity.
     *
     * @return the identity
     */
    public OrderId id() {
        return orderId;
    }

    /**
     * Adds a line.
     *
     * @param line the line
     */
    public void add(final OrderLine line) {
        lines.add(line);
        total = line.price();
    }
}
