package com.example.events.reactive.messaging;

import com.example.events.reactive.application.OrderEvents;
import com.example.events.reactive.domain.OrderPlaced;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;

/**
 * Sends the placed orders through an emitter; the address and the connector are in the configuration.
 */
public class OrderEventsAdapter implements OrderEvents {

    @Channel("orders")
    private Emitter<OrderPlaced> emitter;

    @Override
    public void placed(final OrderPlaced placed) {
        emitter.send(placed);
    }
}
