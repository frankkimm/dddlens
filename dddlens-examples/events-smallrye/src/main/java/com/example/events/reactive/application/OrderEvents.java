package com.example.events.reactive.application;

import com.example.events.reactive.domain.OrderPlaced;

/**
 * Announces orders.
 */
public interface OrderEvents {

    /**
     * Announces a placed order.
     *
     * @param placed the event
     */
    void placed(OrderPlaced placed);
}
