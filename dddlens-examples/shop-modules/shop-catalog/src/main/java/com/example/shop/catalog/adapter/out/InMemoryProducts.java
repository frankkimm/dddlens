package com.example.shop.catalog.adapter.out;

import com.example.shop.catalog.application.Products;
import com.example.shop.catalog.domain.Product;
import com.example.shop.catalog.domain.ProductId;
import com.example.shop.shared.domain.Money;

/**
 * Keeps the products in memory.
 */
public class InMemoryProducts implements Products {

    @Override
    public Product find(final ProductId id) {
        return new Product(id, new Money(100));
    }
}
