package com.example.shop.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * Order of a customer.
 */
public class Order {

    private final OrderId id;
    private final String customer;
    private final List<OrderLine> lines = new ArrayList<>();
    private boolean placed;

    /**
     * Creates an order.
     *
     * @param id       identity
     * @param customer customer name
     */
    public Order(final OrderId id, final String customer) {
        this.id = id;
        this.customer = customer;
    }

    /**
     * Places a new order.
     *
     * @param id       identity
     * @param customer customer name
     * @param lines    ordered lines
     * @return the placed order
     */
    public static Order place(final OrderId id, final String customer, final List<OrderLine> lines) {
        final Order order = new Order(id, customer);
        order.lines.addAll(lines);
        order.placed = true;
        return order;
    }

    /**
     * Sums the quantities of all lines.
     *
     * @return the total quantity
     */
    public int totalQuantity() {
        return lines.stream().mapToInt(OrderLine::quantity).sum();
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
     * Returns the customer.
     *
     * @return the customer name
     */
    public String customer() {
        return customer;
    }

    /**
     * Returns whether the order is placed.
     *
     * @return {@code true} once placed
     */
    public boolean placed() {
        return placed;
    }
}
