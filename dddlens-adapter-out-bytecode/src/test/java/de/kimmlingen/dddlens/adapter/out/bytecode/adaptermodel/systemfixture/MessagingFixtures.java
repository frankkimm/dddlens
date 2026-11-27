package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel.systemfixture;

import jakarta.annotation.Resource;
import jakarta.ejb.ActivationConfigProperty;
import jakarta.ejb.MessageDriven;
import jakarta.jms.JMSContext;
import jakarta.jms.Queue;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jms.annotation.JmsListener;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * Receivers and senders of messages the tests read.
 */
public final class MessagingFixtures {

    /** Name of a queue as constant. */
    public static final String SHIPPED = "orders.shipped";

    private MessagingFixtures() {
    }

    /** Listeners of Spring JMS, Kafka and RabbitMQ. */
    public static class Listeners {

        /**
         * Receives placed orders.
         *
         * @param message message
         */
        @JmsListener(destination = "orders.placed")
        public void placed(final String message) {
            // Fixture.
        }

        /**
         * Receives from two topics.
         *
         * @param message message
         */
        @KafkaListener(topics = {"stock", "prices"})
        public void stock(final String message) {
            // Fixture.
        }

        /**
         * Receives from a queue.
         *
         * @param message message
         */
        @RabbitListener(queues = "invoices")
        public void invoices(final String message) {
            // Fixture.
        }

        /**
         * Receives without name.
         *
         * @param message message
         */
        @KafkaListener
        public void unnamed(final String message) {
            // Fixture.
        }
    }

    /** Message driven bean with its destination in the activation configuration. */
    @MessageDriven(activationConfig = {
        @ActivationConfigProperty(propertyName = "destinationType", propertyValue = "jakarta.jms.Queue"),
        @ActivationConfigProperty(propertyName = "destinationLookup", propertyValue = "java:app/jms/Handling")})
    public static class HandlingBean {

        /**
         * Receives.
         *
         * @param message message
         */
        public void onMessage(final Object message) {
            // Fixture.
        }
    }

    /** Message driven bean with a mapped name only. */
    @MessageDriven(mappedName = "jms/Legacy")
    public static class LegacyBean {
    }

    /** Senders with constant, field and variable destinations. */
    public static class Senders {

        private final JmsTemplate jms = new JmsTemplate();

        private final KafkaTemplate<String, String> kafka = new KafkaTemplate<>();

        private final RabbitTemplate rabbit = new RabbitTemplate();

        @Resource(lookup = "java:app/jms/Misdirected")
        private Queue misdirected;

        private JMSContext context;

        /**
         * Sends to a constant destination.
         */
        public void shipped() {
            jms.convertAndSend(SHIPPED, "shipped");
        }

        /**
         * Sends to a destination given by the caller.
         *
         * @param destination destination
         */
        public void forward(final String destination) {
            jms.convertAndSend(destination, "event");
        }

        /**
         * Sends to a topic.
         */
        public void stock() {
            kafka.send("stock", "changed");
        }

        /**
         * Sends over the default exchange.
         */
        public void invoice() {
            rabbit.convertAndSend("", "invoices", "invoice");
        }

        /**
         * Sends to an injected queue.
         */
        public void misdirect() {
            context.createProducer().send(misdirected, "lost");
        }
    }
}
