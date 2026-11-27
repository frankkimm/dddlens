package com.example.orderimport.application.port.out;

/**
 * Checks products against the catalog.
 */
public interface CatalogPort {

    /**
     * Tells whether a product exists.
     *
     * @param product the product
     * @return {@code true} if it exists
     */
    boolean exists(String product);
}
