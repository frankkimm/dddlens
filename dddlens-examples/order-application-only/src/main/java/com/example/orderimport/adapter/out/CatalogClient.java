package com.example.orderimport.adapter.out;

import com.example.orderimport.application.port.out.CatalogPort;

/**
 * Client of the catalog.
 */
public class CatalogClient implements CatalogPort {

    /**
     * {@inheritDoc}.
     */
    @Override
    public boolean exists(final String product) {
        return true;
    }
}
