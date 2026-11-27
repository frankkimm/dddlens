package com.example.order;

import java.util.ArrayList;
import java.util.List;

/**
 * An order with its lines.
 */
public class Order {

    private final OrderId id;

    private final List<OrderLine> lines = new ArrayList<>();

    /**
     * Creates an order.
     *
     * @param id its identity
     */
    public Order(final OrderId id) {
        this.id = id;
    }

    /**
     * Returns the identity.
     *
     * @return the identity
     */
    public OrderId id() {
        return id;
    }

    /**
     * Adds a line and tells it by mail.
     *
     * @param line the line
     */
    public void add(final OrderLine line) {
        lines.add(line);
        new MailSender().send(line.product());
    }
}
