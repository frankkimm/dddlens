package com.example.ws.shipping;

public class Shipment {

    private final ShipmentId shipmentId;

    public Shipment(final ShipmentId shipmentId) {
        this.shipmentId = shipmentId;
    }

    public ShipmentId id() {
        return shipmentId;
    }
}
