package com.example.orderimport.application.port.out;

import com.example.orderimport.application.model.OrderOverview;
import java.util.Optional;

/**
 * Reads orders from the external source.
 */
public interface OrderSourcePort {

    /**
     * Fetches an order.
     *
     * @param source      name of the source
     * @param orderNumber number of the order
     * @return the order, empty if unknown
     */
    Optional<OrderOverview> fetch(String source, String orderNumber);
}
