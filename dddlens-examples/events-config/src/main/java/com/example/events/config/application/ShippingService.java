package com.example.events.config.application;

import com.example.events.config.domain.Shipment;

/**
 * Ships goods and tells others.
 */
public class ShippingService {

    private final Notifications notifications;

    /**
     * Creates the service.
     *
     * @param notifications where shipments are announced
     */
    public ShippingService(final Notifications notifications) {
        this.notifications = notifications;
    }

    /**
     * Ships a parcel.
     *
     * @param id     identifier
     * @param parcel the parcel
     */
    public void ship(final String id, final String parcel) {
        final Shipment shipment = new Shipment(id, parcel);
        notifications.shipped(shipment);
        notifications.invoice(shipment);
    }
}
