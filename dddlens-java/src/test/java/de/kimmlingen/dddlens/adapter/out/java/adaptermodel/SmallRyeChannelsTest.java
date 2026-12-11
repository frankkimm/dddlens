package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.java.adaptermodel.systemfixture.ReactiveFixtures;
import de.kimmlingen.dddlens.adapter.out.java.smallrye.SmallRyeTechnology;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SmallRye Reactive Messaging")
class SmallRyeChannelsTest {

    private static final Map<String, ConfigurationValue> SETTINGS = Map.of(
        "mp.messaging.incoming.orders-in.connector", value("mp.messaging.incoming.orders-in.connector",
            Map.of("", "smallrye-amqp")),
        "mp.messaging.incoming.orders-in.address", value("mp.messaging.incoming.orders-in.address",
            Map.of("", "shop.orders", "dev", "dev.orders")),
        "mp.messaging.incoming.prices.connector", value("mp.messaging.incoming.prices.connector",
            Map.of("", "smallrye-kafka")),
        "mp.messaging.incoming.prices.topic", value("mp.messaging.incoming.prices.topic",
            Map.of("", "prices-topic")),
        "mp.messaging.outgoing.priced.connector", value("mp.messaging.outgoing.priced.connector",
            Map.of("", "smallrye-kafka")),
        "mp.messaging.outgoing.shipments.connector", value("mp.messaging.outgoing.shipments.connector",
            Map.of("", "smallrye-jms")));

    private static CodeTypes code;

    private static JavaTechnologies channels;

    @BeforeAll
    static void open() {
        code = SystemFixtureTypes.open();
        channels = new JavaTechnologies(List.of(new SmallRyeTechnology(entries -> SETTINGS)), code,
            new CallSiteCache(code), "", List.of());
    }

    @AfterAll
    static void close() {
        code.close();
    }

    @Test
    @DisplayName("reads a receiving method with address and connector from mp.messaging")
    void shouldReadIncoming() {
        final List<MessageChannel> received = channels.received(type(ReactiveFixtures.OrderReceiver.class));

        assertThat(texts(received)).containsExactly("amqp in orders-in onOrder");
        assertThat(received.getFirst().configuration().values()).containsEntry("", "shop.orders")
            .containsEntry("dev", "dev.orders");
        assertThat(received.getFirst().messageTypes()).extracting(type -> type.simpleName())
            .containsExactly("ReactiveFixtures.OrderPlaced");
    }

    @Test
    @DisplayName("reads a method that receives and sends as receiver and sender, the topic as address")
    void shouldReadProcessor() {
        final List<MessageChannel> received = channels.received(type(ReactiveFixtures.PriceProcessor.class));

        assertThat(texts(received)).containsExactly("kafka in prices price");
        assertThat(received.getFirst().configuration().key()).isEqualTo("mp.messaging.incoming.prices.topic");
        final List<MessageChannel> sent = channels.sent(type(ReactiveFixtures.PriceProcessor.class));
        assertThat(texts(sent)).containsExactly("kafka out priced price");
        assertThat(sent.getFirst().configuration().values()).containsEntry("", "priced");
    }

    @Test
    @DisplayName("leaves out a channel the application connects with itself without connector")
    void shouldLeaveOutInternalChannels() {
        assertThat(channels.received(type(ReactiveFixtures.InternalPipeline.class))).isEmpty();
        assertThat(channels.sent(type(ReactiveFixtures.InternalPipeline.class))).isEmpty();
    }

    @Test
    @DisplayName("reads senders through an emitter in a field or given to the constructor")
    void shouldReadEmitters() {
        final List<MessageChannel> shipments = channels.sent(type(ReactiveFixtures.ShipmentSender.class));

        assertThat(texts(shipments)).containsExactly("jms out shipments ship");
        assertThat(shipments.getFirst().messageTypes()).extracting(type -> type.simpleName())
            .containsExactly("ReactiveFixtures.ShipmentSent");
        assertThat(texts(channels.sent(type(ReactiveFixtures.AuditSender.class))))
            .containsExactly("smallrye out audit record");
    }

    private static ConfigurationValue value(final String key, final Map<String, String> values) {
        return new ConfigurationValue(key, values);
    }

    private static net.bytebuddy.description.type.TypeDescription type(final Class<?> fixture) {
        return SystemFixtureTypes.type(code, fixture);
    }

    private static List<String> texts(final List<MessageChannel> found) {
        return found.stream().map(channel -> channel.technology().label() + " " + channel.flow().label() + " "
            + (channel.named() ? channel.name() : "-") + " " + channel.method()).toList();
    }
}
