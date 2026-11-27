package com.example.orderimport.adapter.out;

import com.example.orderimport.application.model.OrderOverview;
import com.example.orderimport.application.port.out.OrderSourcePort;
import java.util.Optional;

/**
 * Client of the external order source.
 */
public class OrderSourceClient implements OrderSourcePort {

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<OrderOverview> fetch(final String source, final String orderNumber) {
        return Optional.empty();
    }
}
