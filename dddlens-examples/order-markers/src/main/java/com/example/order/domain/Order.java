package com.example.order.domain;

import io.domainlifecycles.domain.types.AggregateRoot;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Order placed by a customer.
 */
public class Order implements AggregateRoot<OrderId> {

    private final OrderId orderId;
    private final List<OrderLine> lines = new ArrayList<>();
    private final Address shippingAddress;
    private long version;

    /**
     * Creates an order.
     *
     * @param orderId         identity
     * @param shippingAddress shipping address
     */
    public Order(final OrderId orderId, final Address shippingAddress) {
        this.orderId = orderId;
        this.shippingAddress = shippingAddress;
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
     * Returns the version for optimistic locking.
     *
     * @return the version
     */
    public long concurrencyVersion() {
        return version;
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
     * Returns the total of all lines.
     *
     * @return the total
     */
    public Money total() {
        return lines.stream().map(OrderLine::subtotal).reduce(Money::plus)
            .orElse(new Money(BigDecimal.ZERO, "EUR"));
    }

    /**
     * Places the order.
     *
     * @return the event
     */
    public OrderPlaced place() {
        version++;
        return new OrderPlaced(orderId, total());
    }
}
