package com.example.shop.catalog.domain;

import com.example.shop.shared.domain.Money;

/**
 * A product of the catalog with its price.
 */
public class Product {

    private final ProductId id;

    private final Money price;

    /**
     * Creates a product.
     *
     * @param id    its identity
     * @param price its price
     */
    public Product(final ProductId id, final Money price) {
        this.id = id;
        this.price = price;
    }

    /**
     * Returns the identity.
     *
     * @return the identity
     */
    public ProductId id() {
        return id;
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
