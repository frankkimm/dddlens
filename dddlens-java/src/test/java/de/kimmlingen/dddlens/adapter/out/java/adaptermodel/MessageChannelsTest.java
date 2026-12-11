package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.java.adaptermodel.systemfixture.ClientFixtures;
import de.kimmlingen.dddlens.adapter.out.java.adaptermodel.systemfixture.MessagingFixtures;
import de.kimmlingen.dddlens.domain.adapter.Destination;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("MessageChannels")
class MessageChannelsTest {

    private static CodeTypes code;

    private static JavaTechnologies channels;

    @BeforeAll
    static void open() {
        code = SystemFixtureTypes.open();
        channels = new JavaTechnologies(JavaTechnologies.shipped(), code, new CallSiteCache(code), "", List.of());
    }

    @AfterAll
    static void close() {
        code.close();
    }

    @Test
    @DisplayName("reads the destinations of the listeners of JMS, Kafka and RabbitMQ")
    void shouldReadListeners() {
        assertThat(texts(channels.received(type(MessagingFixtures.Listeners.class)))).containsExactly(
            "jms in orders.placed placed", "kafka in stock stock", "kafka in prices stock",
            "rabbit in invoices invoices", "kafka in - unnamed");
    }

    @Test
    @DisplayName("reads the destination of a message driven bean")
    void shouldReadMessageDrivenBeans() {
        assertThat(texts(channels.received(type(MessagingFixtures.HandlingBean.class))))
            .containsExactly("jms in java:app/jms/Handling onMessage");
        assertThat(texts(channels.received(type(MessagingFixtures.LegacyBean.class))))
            .containsExactly("jms in jms/Legacy onMessage");
    }

    @Test
    @DisplayName("reads the destinations of senders from constants and injected queues")
    void shouldReadSenders() {
        assertThat(texts(channels.sent(type(MessagingFixtures.Senders.class)))).containsExactly(
            "jms out orders.shipped shipped", "jms out - forward", "kafka out stock stock",
            "rabbit out invoices invoice", "jms out java:app/jms/Misdirected misdirect");
    }

    @Test
    @DisplayName("names a destination by the configuration key of a constructor parameter, through field, variable and factory")
    void shouldNameDestinationByConfiguredConstructorParameter() {
        final List<MessageChannel> sent = channels.sent(type(MessagingFixtures.ConfiguredSender.class));
        assertThat(texts(sent)).containsExactly("jms out events.artemis.address send");
        assertThat(sent.getFirst().source()).isEqualTo(MessageChannel.NameSource.CONFIGURATION);
        assertThat(sent.getFirst().configuration().key()).isEqualTo("events.artemis.address");
        final Destination destination = sent.getFirst().destination();
        assertThat(destination.choice().setting().key()).isEqualTo("events.artemis.routing");
        assertThat(destination.choice().value()).isEqualTo("MULTICAST");
        assertThat(destination.choice().whenEqual()).isEqualTo(Destination.Distribution.PUBLISH_SUBSCRIBE);
        assertThat(destination.choice().otherwise()).isEqualTo(Destination.Distribution.POINT_TO_POINT);
        assertThat(destination.distribution()).containsExactly(Map.entry("", Destination.Distribution.POINT_TO_POINT));
    }

    @Test
    @DisplayName("names Kafka and RabbitMQ destinations by configured fields and placeholders with default")
    void shouldNameBrokerDestinationsByConfiguration() {
        final List<MessageChannel> sent = channels.sent(type(MessagingFixtures.ConfiguredBrokerSender.class));
        final List<MessageChannel> received = channels.received(
            type(MessagingFixtures.ConfiguredRabbitListener.class));

        assertThat(texts(sent)).containsExactlyInAnyOrder("kafka out orders.out forward",
            "rabbit out invoices.out forward");
        assertThat(sent).allSatisfy(channel -> assertThat(channel.source())
            .isEqualTo(MessageChannel.NameSource.CONFIGURATION));
        assertThat(texts(received)).containsExactly("rabbit in invoices.in invoices");
        assertThat(received.getFirst().configuration().values()).containsExactly(Map.entry("", "invoices"));
    }

    @Test
    @DisplayName("reads listeners on the class through their handler methods")
    void shouldReadClassLevelListeners() {
        assertThat(texts(channels.received(type(MessagingFixtures.ClassLevelKafkaListener.class))))
            .containsExactly("kafka in payments payment");
        assertThat(texts(channels.received(type(MessagingFixtures.ClassLevelRabbitListener.class))))
            .containsExactly("rabbit in refunds refund");
    }

    @Test
    @DisplayName("names Kafka listeners by a topic pattern without wildcards and by a field of the listener")
    void shouldReadKafkaPatternsAndListenerFields() {
        assertThat(texts(channels.received(type(MessagingFixtures.PatternKafkaListener.class)))).containsExactly(
            "kafka in single.topic single", "kafka in - many", "kafka in bean-topic bean");
    }

    @Test
    @DisplayName("reads RabbitMQ listeners on bindings from the exchange with the queue as subscription")
    void shouldReadRabbitBindings() {
        final List<MessageChannel> received = channels.received(
            type(MessagingFixtures.BindingRabbitListener.class));

        assertThat(texts(received)).containsExactly("rabbit in orders bound", "rabbit in invoices declared");
        assertThat(received.getFirst().destination().address()).isEqualTo("orders");
        assertThat(received.getFirst().subscriptions()).containsExactly("orders-billing");
        assertThat(received.getFirst().destination().distributions())
            .containsExactly(Destination.Distribution.PUBLISH_SUBSCRIBE);
        assertThat(received.get(1).destination()).isNull();
    }

    @Test
    @DisplayName("knows a receiver by the address of its fully qualified queue and keeps the queue")
    void shouldSplitFullyQualifiedQueue() {
        final MessageChannel received = channels.received(type(MessagingFixtures.QueueListener.class)).getFirst();

        assertThat(received.name()).isEqualTo("shop.events::billing");
        assertThat(received.knownNames()).containsExactly("shop.events");
        assertThat(received.subscriptions()).containsExactly("billing");
        assertThat(channels.received(type(MessagingFixtures.Listeners.class)).getFirst().subscriptions()).isEmpty();
    }

    @Test
    @DisplayName("knows the type of the messages passed to the sending call or serialised before it")
    void shouldKnowMessageTypes() {
        final List<MessageChannel> sent = channels.sent(type(MessagingFixtures.TypedSender.class));

        assertThat(sent).extracting(MessageChannel::name, channel -> channel.messageTypes().stream()
            .map(message -> message.simpleName()).toList())
            .containsExactly(org.assertj.core.groups.Tuple.tuple("shop.shipped", List.of("MessagingFixtures.OrderShipped")),
                org.assertj.core.groups.Tuple.tuple("shop.invoices", List.of("MessagingFixtures.InvoiceCreatedPayload")));
        assertThat(channels.sent(type(MessagingFixtures.TopicSender.class)).getFirst().messageTypes()).isEmpty();
    }

    @Test
    @DisplayName("knows per method the own types it serialises, also without sending")
    void shouldKnowSerializations() {
        assertThat(channels.serializations(type(MessagingFixtures.TypedSender.class)))
            .extracting(found -> found.method(), found -> found.messages().stream()
                .map(message -> message.simpleName()).toList())
            .containsExactly(org.assertj.core.groups.Tuple.tuple("invoiced",
                List.of("MessagingFixtures.InvoiceCreatedPayload")));
        assertThat(channels.serializations(type(MessagingFixtures.TopicSender.class))).isEmpty();
    }

    @Test
    @DisplayName("takes the own type a method hands to a helper that serialises an Object, for that method")
    void shouldKnowSerializationsThroughHelpers() {
        assertThat(channels.serializations(type(MessagingFixtures.HelperSerializer.class)))
            .extracting(found -> found.method(), found -> found.messages().stream()
                .map(message -> message.simpleName()).toList())
            .containsExactly(org.assertj.core.groups.Tuple.tuple("serialize",
                List.of("MessagingFixtures.InvoiceCreatedPayload")));
    }

    @Test
    @DisplayName("tells the distribution of a destination created as topic")
    void shouldTellDistributionOfTopic() {
        final List<MessageChannel> sent = channels.sent(type(MessagingFixtures.TopicSender.class));
        assertThat(texts(sent)).containsExactly("jms out prices publish");
        assertThat(sent.getFirst().destination().distribution()).containsExactly(
            Map.entry("", Destination.Distribution.PUBLISH_SUBSCRIBE));
        assertThat(sent.getFirst().destination().choice()).isNull();
    }

    @Test
    @DisplayName("names a destination by a Spring property with default on a constructor parameter")
    void shouldNameDestinationBySpringProperty() {
        final List<MessageChannel> sent = channels.sent(type(MessagingFixtures.SpringConfiguredSender.class));
        assertThat(texts(sent)).containsExactly("jms out billing.queue bill");
        assertThat(sent.getFirst().configuration().values()).containsEntry("", "billing");
    }

    @Test
    @DisplayName("names a listener by the key of a placeholder")
    void shouldNameListenerByPlaceholder() {
        final List<MessageChannel> received = channels.received(type(MessagingFixtures.ConfiguredListener.class));
        assertThat(texts(received)).containsExactly("kafka in orders.topic orders");
        assertThat(received.getFirst().source()).isEqualTo(MessageChannel.NameSource.CONFIGURATION);
    }

    @Test
    @DisplayName("finds no channel in a class without messaging")
    void shouldFindNothingElse() {
        assertThat(channels.received(type(ClientFixtures.Quiet.class))).isEmpty();
        assertThat(channels.sent(type(ClientFixtures.Quiet.class))).isEmpty();
        assertThat(channels.sent(type(ClientFixtures.StockClient.class))).isEmpty();
    }

    private static net.bytebuddy.description.type.TypeDescription type(final Class<?> fixture) {
        return SystemFixtureTypes.type(code, fixture);
    }

    private static List<String> texts(final List<MessageChannel> found) {
        return found.stream().map(channel -> channel.technology().label() + " " + channel.flow().label() + " "
            + (channel.named() ? channel.name() : "-") + " " + channel.method()).toList();
    }
}
