package com.example.order.domain;

import io.domainlifecycles.domain.types.Entity;
import java.math.BigDecimal;

/**
 * Line of an order.
 */
public class OrderLine implements Entity<OrderLineId> {

    private final OrderLineId lineId;
    private final String product;
    private final Money price;
    private final int quantity;

    /**
     * Creates a line.
     *
     * @param lineId   identity
     * @param product  product name
     * @param price    price per piece
     * @param quantity number of pieces
     */
    public OrderLine(final OrderLineId lineId, final String product, final Money price, final int quantity) {
        this.lineId = lineId;
        this.product = product;
        this.price = price;
        this.quantity = quantity;
    }

    /**
     * Returns the identity.
     *
     * @return the identity
     */
    public OrderLineId id() {
        return lineId;
    }

    /**
     * Returns the version for optimistic locking.
     *
     * @return always 0
     */
    public long concurrencyVersion() {
        return 0;
    }

    /**
     * Returns price times quantity.
     *
     * @return the subtotal
     */
    public Money subtotal() {
        return new Money(price.amount().multiply(BigDecimal.valueOf(quantity)), price.currency());
    }
}
