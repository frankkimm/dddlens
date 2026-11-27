package com.example.shop.catalog.application;

import com.example.shop.catalog.domain.Product;
import com.example.shop.catalog.domain.ProductId;

/**
 * Stores the products.
 */
public interface Products {

    /**
     * Finds a product.
     *
     * @param id its identity
     * @return the product
     */
    Product find(ProductId id);
}
