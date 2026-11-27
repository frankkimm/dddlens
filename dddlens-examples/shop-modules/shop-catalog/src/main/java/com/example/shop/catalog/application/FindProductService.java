package com.example.shop.catalog.application;

import com.example.shop.catalog.domain.Product;
import com.example.shop.catalog.domain.ProductId;

/**
 * Finds products in the store of the catalog.
 */
public class FindProductService implements FindProduct {

    private final Products products;

    /**
     * Creates the service.
     *
     * @param products store of the products
     */
    public FindProductService(final Products products) {
        this.products = products;
    }

    @Override
    public Product find(final ProductId id) {
        return products.find(id);
    }
}
