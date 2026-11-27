package com.example.order.domain;

import java.util.ArrayList;
import java.util.List;
import org.jmolecules.ddd.types.AggregateRoot;

/**
 * Order; aggregate root by jMolecules interface.
 */
public class Order implements AggregateRoot<Order, OrderId> {

    private final OrderId orderId;
    private final List<OrderLine> lines = new ArrayList<>();
    private Coupon coupon;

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
    @Override
    public OrderId getId() {
        return orderId;
    }

    /**
     * Adds a line.
     *
     * @param line the line
     */
    public void addLine(final OrderLine line) {
        lines.add(line);
    }

    /**
     * Applies a coupon.
     *
     * @param applied the coupon
     */
    public void apply(final Coupon applied) {
        this.coupon = applied;
    }
}
