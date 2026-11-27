package com.example.shop.shipping.domain;

import com.example.shop.shared.domain.Money;

/**
 * A shipment with the cost of sending it.
 */
public class Shipment {

    private final ShipmentId id;

    private final Money cost;

    /**
     * Creates a shipment.
     *
     * @param id   its identity
     * @param cost the cost of sending it
     */
    public Shipment(final ShipmentId id, final Money cost) {
        this.id = id;
        this.cost = cost;
    }

    /**
     * Returns the identity.
     *
     * @return the identity
     */
    public ShipmentId id() {
        return id;
    }

    /**
     * Returns the cost.
     *
     * @return the cost
     */
    public Money cost() {
        return cost;
    }
}
