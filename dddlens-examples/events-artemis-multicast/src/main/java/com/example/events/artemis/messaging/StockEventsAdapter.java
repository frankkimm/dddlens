package com.example.events.artemis.messaging;

import com.example.events.artemis.application.StockEvents;
import com.example.events.artemis.domain.StockLevel;
import jakarta.jms.Destination;
import jakarta.jms.JMSContext;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Sends the changes of the stock to the address of the configuration, as a queue or a topic depending on the
 * configured routing.
 */
public class StockEventsAdapter implements StockEvents {

    private final JMSContext context;

    private final String address;

    private final Routing routing;

    /**
     * Creates the adapter.
     *
     * @param context the connection to the broker
     * @param address the address
     * @param routing how the broker hands the messages on
     */
    public StockEventsAdapter(final JMSContext context,
            @ConfigProperty(name = "stock.events.address") final String address,
            @ConfigProperty(name = "stock.events.routing", defaultValue = "ANYCAST") final Routing routing) {
        this.context = context;
        this.address = address;
        this.routing = routing;
    }

    @Override
    public void changed(final StockLevel level) {
        final Destination destination = routing == Routing.MULTICAST ? context.createTopic(address)
            : context.createQueue(address);
        context.createProducer().send(destination, level.article() + "=" + level.quantity());
    }
}
