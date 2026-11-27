package com.example.shop.shipping.application;

import com.example.shop.shipping.domain.ShipmentId;

/**
 * Ships an order.
 */
public interface ShipOrder {

    /**
     * Ships an order.
     *
     * @param order the number of the order
     * @return the identity of the shipment
     */
    ShipmentId ship(long order);
}
