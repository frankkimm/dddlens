package com.example.shop.domain;

import com.example.shop.domain.common.Money;

/**
 * Line of an order.
 */
public class OrderLine {

    private final OrderLineId lineId;
    private final String product;
    private final Money price;

    /**
     * Creates a line.
     *
     * @param lineId  identity
     * @param product product
     * @param price   price
     */
    public OrderLine(final OrderLineId lineId, final String product, final Money price) {
        this.lineId = lineId;
        this.product = product;
        this.price = price;
    }

    /**
     * Returns the price.
     *
     * @return the price
     */
    public Money price() {
        return price;
    }
}
