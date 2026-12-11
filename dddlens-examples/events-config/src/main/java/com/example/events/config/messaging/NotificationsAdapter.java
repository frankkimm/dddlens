package com.example.events.config.messaging;

import com.example.events.config.application.Notifications;
import com.example.events.config.domain.Shipment;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * Sends the notifications: the queue of the shipments from a constructor parameter of MicroProfile Config, the topic
 * of the invoices from a field of Spring.
 */
public class NotificationsAdapter implements Notifications {

    private final JmsTemplate jms;

    private final KafkaTemplate<String, String> kafka;

    private final String queue;

    @Value("${invoices.topic}")
    private String topic;

    /**
     * Creates the adapter.
     *
     * @param jms   sender of JMS messages
     * @param kafka sender of Kafka records
     * @param queue the queue of the shipments
     */
    public NotificationsAdapter(final JmsTemplate jms, final KafkaTemplate<String, String> kafka,
            @ConfigProperty(name = "shipments.queue") final String queue) {
        this.jms = jms;
        this.kafka = kafka;
        this.queue = queue;
    }

    @Override
    public void shipped(final Shipment shipment) {
        jms.convertAndSend(queue, shipment.id());
    }

    @Override
    public void invoice(final Shipment shipment) {
        kafka.send(topic, shipment.id());
    }
}
