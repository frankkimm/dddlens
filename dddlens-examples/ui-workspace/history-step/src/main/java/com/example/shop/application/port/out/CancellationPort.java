package com.example.shop.application.port.out;

import com.example.shop.domain.OrderId;

/**
 * Records cancelled orders.
 */
public interface CancellationPort {

    /**
     * Records a cancellation.
     *
     * @param id the cancelled order
     */
    void record(OrderId id);
}
