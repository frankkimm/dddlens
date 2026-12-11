package com.example.events.config.application;

import com.example.events.config.domain.Shipment;

/**
 * Tells others about shipments.
 */
public interface Notifications {

    /**
     * Announces a shipment.
     *
     * @param shipment the shipment
     */
    void shipped(Shipment shipment);

    /**
     * Asks for an invoice of a shipment.
     *
     * @param shipment the shipment
     */
    void invoice(Shipment shipment);
}
