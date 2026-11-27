package com.example.shop.shipping.adapter.in;

import com.example.shop.shipping.application.ShipOrder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Interface of the shipping for the browser.
 */
@RestController
@RequestMapping("/shipments")
public class ShipmentController {

    private final ShipOrder shipOrder;

    /**
     * Creates the controller.
     *
     * @param shipOrder the use case
     */
    public ShipmentController(final ShipOrder shipOrder) {
        this.shipOrder = shipOrder;
    }

    /**
     * Ships an order.
     *
     * @param order the number of the order
     * @return the number of the shipment
     */
    @PostMapping
    public long ship(final long order) {
        return shipOrder.ship(order).value();
    }
}
