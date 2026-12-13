package com.example.shipping.application.port.in;

import com.example.shipping.domain.Shipment;

/**
 * Picks, packs and labels the parcels of an order.
 */
public interface ShipOrderUseCase {

    /**
     * Picks the goods.
     *
     * @param orderId the order
     */
    void pick(String orderId);

    /**
     * Packs the goods.
     *
     * @param orderId the order
     * @return the shipment
     */
    Shipment pack(String orderId);

    /**
     * Prints the label.
     *
     * @param shipment the shipment
     */
    void label(Shipment shipment);
}
