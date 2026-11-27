package org.springframework.amqp.rabbit.core;

/** Stand-in for the template of Spring AMQP in the tests. */
public class RabbitTemplate {

    /**
     * Sends a message.
     *
     * @param exchange   exchange
     * @param routingKey routing key
     * @param message    message
     */
    public void convertAndSend(final String exchange, final String routingKey, final Object message) {
        // Stand-in.
    }
}
