package com.example.events.reactive.messaging;

import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.eclipse.microprofile.reactive.messaging.Outgoing;

/**
 * Receives prices and sends them on rounded; the prices topic has no address in the configuration, so its logical
 * name is the topic.
 */
public class PriceProcessor {

    /**
     * Rounds a price.
     *
     * @param price the price
     * @return the rounded price
     */
    @Incoming("prices")
    @Outgoing("priced")
    public String round(final String price) {
        return price;
    }
}
