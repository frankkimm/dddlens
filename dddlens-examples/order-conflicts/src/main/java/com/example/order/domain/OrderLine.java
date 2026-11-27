package com.example.order.domain;

import io.domainlifecycles.domain.types.Entity;

/**
 * Line of an order; the code says entity, the configuration contradicts it.
 */
public class OrderLine implements Entity<OrderLineId> {

    private final OrderLineId lineId;
    private final String product;

    /**
     * Creates a line.
     *
     * @param lineId  identity
     * @param product product
     */
    public OrderLine(final OrderLineId lineId, final String product) {
        this.lineId = lineId;
        this.product = product;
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
}
