package com.example.shop.shipping.adapter.out;

import com.example.shop.shipping.application.Shipments;
import com.example.shop.shipping.domain.Shipment;
import java.util.ArrayList;
import java.util.List;

/**
 * Keeps the shipments in memory.
 */
public class InMemoryShipments implements Shipments {

    private final List<Shipment> stored = new ArrayList<>();

    @Override
    public void save(final Shipment shipment) {
        stored.add(shipment);
    }
}
