package com.example.events.config.messaging;

import org.springframework.kafka.annotation.KafkaListener;

/**
 * Receives payments; the topic is a key of the configuration whose value refers to another key.
 */
public class PaymentListener {

    /**
     * Receives a payment.
     *
     * @param payment the payment
     */
    @KafkaListener(topics = "${payments.topic}")
    public void paid(final String payment) {
        // Nothing runs.
    }
}
