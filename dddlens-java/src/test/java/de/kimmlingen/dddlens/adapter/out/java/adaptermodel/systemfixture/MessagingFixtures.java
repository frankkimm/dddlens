package de.kimmlingen.dddlens.adapter.out.java.adaptermodel.systemfixture;

import jakarta.annotation.Resource;
import jakarta.ejb.ActivationConfigProperty;
import jakarta.ejb.MessageDriven;
import jakarta.jms.Destination;
import jakarta.jms.JMSContext;
import jakarta.jms.Queue;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitHandler;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jms.annotation.JmsListener;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.kafka.annotation.KafkaHandler;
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

    /** Reads its own queue below a shared address, by fully qualified queue name. */
    public static class QueueListener {

        /**
         * Receives events through the queue of billing.
         *
         * @param message message
         */
        @JmsListener(destination = "shop.events::billing")
        public void onEvent(final String message) {
            // Fixture.
        }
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

    /** Distribution of a destination, read from the configuration. */
    public enum Routing {
        /** One receiver per message. */
        ANYCAST,
        /** Every subscription. */
        MULTICAST
    }

    /**
     * Sends to an address read from the configuration by a constructor parameter, through a field and a local
     * variable, as a queue or a topic depending on a configured routing.
     */
    public static class ConfiguredSender {

        private final JMSContext context;

        private final String address;

        private final Routing routing;

        /**
         * Creates the sender.
         *
         * @param context the context
         * @param address the address
         * @param routing the routing
         */
        public ConfiguredSender(final JMSContext context,
                @ConfigProperty(name = "events.artemis.address") final String address,
                @ConfigProperty(name = "events.artemis.routing", defaultValue = "ANYCAST") final Routing routing) {
            this.context = context;
            this.address = address;
            this.routing = routing;
        }

        /**
         * Sends an event.
         *
         * @param payload the event
         */
        public void send(final String payload) {
            final Destination destination = routing == Routing.MULTICAST ? context.createTopic(address)
                : context.createQueue(address);
            context.createProducer().send(destination, payload);
        }
    }

    /**
     * A message passed to the template as object.
     *
     * @param order the order
     */
    public record OrderShipped(String order) {
    }

    /**
     * A message serialised before it is sent as text.
     *
     * @param invoice the invoice
     */
    public record InvoiceCreatedPayload(String invoice) {
    }

    /** Sends messages whose types the code shows: passed as object, or serialised in the same method. */
    public static class TypedSender {

        private final JmsTemplate jms;
        private final com.fasterxml.jackson.databind.ObjectMapper mapper;

        /**
         * Creates the sender.
         *
         * @param jms    the template
         * @param mapper the serialiser
         */
        public TypedSender(final JmsTemplate jms, final com.fasterxml.jackson.databind.ObjectMapper mapper) {
            this.jms = jms;
            this.mapper = mapper;
        }

        /**
         * Sends the shipped order as object.
         *
         * @param order the order
         */
        public void shipped(final String order) {
            jms.convertAndSend("shop.shipped", new OrderShipped(order));
        }

        /**
         * Sends the invoice as JSON text.
         *
         * @param invoice the invoice
         * @throws com.fasterxml.jackson.core.JsonProcessingException if it cannot be serialised
         */
        public void invoiced(final String invoice) throws com.fasterxml.jackson.core.JsonProcessingException {
            final Object payload = new InvoiceCreatedPayload(invoice);
            jms.convertAndSend("shop.invoices", mapper.writeValueAsString(payload));
        }
    }

    /** Serialises through a helper that takes the payload as {@code Object}; the caller hands it the own type. */
    public static class HelperSerializer {

        private final com.fasterxml.jackson.databind.ObjectMapper mapper;

        /**
         * Creates the serialiser.
         *
         * @param mapper the serialiser
         */
        public HelperSerializer(final com.fasterxml.jackson.databind.ObjectMapper mapper) {
            this.mapper = mapper;
        }

        /**
         * Serialises the invoice.
         *
         * @param invoice the invoice
         * @return the JSON text
         * @throws com.fasterxml.jackson.core.JsonProcessingException if it cannot be serialised
         */
        public String serialize(final String invoice) throws com.fasterxml.jackson.core.JsonProcessingException {
            return toJson(payload(invoice));
        }

        private static InvoiceCreatedPayload payload(final String invoice) {
            return new InvoiceCreatedPayload(invoice);
        }

        String toJson(final Object payload) throws com.fasterxml.jackson.core.JsonProcessingException {
            return mapper.writeValueAsString(payload);
        }
    }

    /** Sends to a topic created from a constant name. */
    public static class TopicSender {

        private final JMSContext context;

        /**
         * Creates the sender.
         *
         * @param context the context
         */
        public TopicSender(final JMSContext context) {
            this.context = context;
        }

        /**
         * Publishes a price.
         *
         * @param price the price
         */
        public void publish(final String price) {
            context.createProducer().send(context.createTopic("prices"), price);
        }
    }

    /** Sends to a queue named by a Spring property on a constructor parameter. */
    public static class SpringConfiguredSender {

        private final JmsTemplate jms;

        private final String queue;

        /**
         * Creates the sender.
         *
         * @param jms   the template
         * @param queue the queue
         */
        public SpringConfiguredSender(final JmsTemplate jms, @Value("${billing.queue:billing}") final String queue) {
            this.jms = jms;
            this.queue = queue;
        }

        /**
         * Sends an invoice.
         */
        public void bill() {
            final String target = queue;
            jms.convertAndSend(target, "invoice");
        }
    }

    /** Sends to a topic and a queue whose names a field injected from the configuration holds. */
    public static class ConfiguredBrokerSender {

        @Value("${orders.out}")
        private String topic;

        @Value("${invoices.out:invoices}")
        private String queue;

        private final KafkaTemplate<String, String> kafka = new KafkaTemplate<>();

        private final RabbitTemplate rabbit = new RabbitTemplate();

        /**
         * Sends an order and an invoice.
         *
         * @param order the order
         */
        public void forward(final String order) {
            kafka.send(topic, order);
            rabbit.convertAndSend("", queue, order);
        }
    }

    /** Receives in handler methods of a listener class. */
    @KafkaListener(topics = "payments")
    public static class ClassLevelKafkaListener {

        /**
         * Receives a payment.
         *
         * @param message the message
         */
        @KafkaHandler
        public void payment(final String message) {
            // Fixture.
        }

        /**
         * Receives nothing: no handler.
         *
         * @param message the message
         */
        public void helper(final String message) {
            // Fixture.
        }
    }

    /** Receives in handler methods of a RabbitMQ listener class. */
    @RabbitListener(queues = "refunds")
    public static class ClassLevelRabbitListener {

        /**
         * Receives a refund.
         *
         * @param message the message
         */
        @RabbitHandler
        public void refund(final String message) {
            // Fixture.
        }
    }

    /** Receives from topics named by a pattern and by a field of the listener. */
    public static class PatternKafkaListener {

        private final String topic = "bean-topic";

        /**
         * Receives from the single topic of the pattern.
         *
         * @param message the message
         */
        @KafkaListener(topicPattern = "single.topic")
        public void single(final String message) {
            // Fixture.
        }

        /**
         * Receives from all topics of the pattern.
         *
         * @param message the message
         */
        @KafkaListener(topicPattern = "orders-.*")
        public void many(final String message) {
            // Fixture.
        }

        /**
         * Receives from the topic in the field.
         *
         * @param message the message
         */
        @KafkaListener(topics = "#{__listener.topic}")
        public void bean(final String message) {
            // Fixture.
        }

        /**
         * Returns the topic, as the expression reads it.
         *
         * @return the topic
         */
        public String getTopic() {
            return topic;
        }
    }

    /** Receives through bindings and declared queues. */
    public static class BindingRabbitListener {

        /**
         * Receives from an exchange through a bound queue.
         *
         * @param message the message
         */
        @RabbitListener(bindings = @QueueBinding(exchange = @Exchange(name = "orders", type = "topic"),
            value = @org.springframework.amqp.rabbit.annotation.Queue(name = "orders-billing"), key = "#"))
        public void bound(final String message) {
            // Fixture.
        }

        /**
         * Receives from a declared queue.
         *
         * @param message the message
         */
        @RabbitListener(queuesToDeclare = @org.springframework.amqp.rabbit.annotation.Queue("invoices"))
        public void declared(final String message) {
            // Fixture.
        }
    }

    /** Receives from a queue named by a placeholder with default. */
    public static class ConfiguredRabbitListener {

        /**
         * Receives an invoice.
         *
         * @param message the message
         */
        @RabbitListener(queues = "${invoices.in:invoices}")
        public void invoices(final String message) {
            // Fixture.
        }
    }

    /** Receives from a destination named by a placeholder of the configuration. */
    public static class ConfiguredListener {

        /**
         * Receives an order.
         *
         * @param message the message
         */
        @KafkaListener(topics = "${orders.topic}")
        public void orders(final String message) {
            // Fixture.
        }
    }
}
