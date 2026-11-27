package com.example.shop.shipping.application;

import com.example.shop.shared.domain.Money;
import com.example.shop.shipping.domain.Shipment;
import com.example.shop.shipping.domain.ShipmentId;

/**
 * Ships orders and stores the shipments.
 */
public class ShipOrderService implements ShipOrder {

    private final Shipments shipments;

    /**
     * Creates the service.
     *
     * @param shipments store of the shipments
     */
    public ShipOrderService(final Shipments shipments) {
        this.shipments = shipments;
    }

    @Override
    public ShipmentId ship(final long order) {
        final Shipment shipment = new Shipment(new ShipmentId(order), new Money(490));
        shipments.save(shipment);
        return shipment.id();
    }
}
