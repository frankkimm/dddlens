package com.example.shop.shipping.application;

import com.example.shop.shipping.domain.Shipment;

/**
 * Stores the shipments.
 */
public interface Shipments {

    /**
     * Stores a shipment.
     *
     * @param shipment the shipment
     */
    void save(Shipment shipment);
}
