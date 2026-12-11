package com.example.events.config.domain;

/**
 * A shipment of goods.
 *
 * @param id     identifier
 * @param parcel the parcel
 */
public record Shipment(String id, String parcel) {
}
