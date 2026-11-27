package com.example.shop.catalog.application;

import com.example.shop.catalog.domain.Product;
import com.example.shop.catalog.domain.ProductId;

/**
 * Finds a product of the catalog.
 */
public interface FindProduct {

    /**
     * Finds a product.
     *
     * @param id its identity
     * @return the product
     */
    Product find(ProductId id);
}
