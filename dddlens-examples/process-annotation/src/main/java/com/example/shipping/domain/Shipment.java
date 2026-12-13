package com.example.shipping.domain;

/**
 * A shipment of an order.
 *
 * @param orderId the order
 * @param parcels number of parcels
 */
public record Shipment(String orderId, int parcels) {
}
