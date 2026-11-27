package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel.systemfixture.ClientFixtures;
import de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel.systemfixture.MessagingFixtures;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("MessageChannels")
class MessageChannelsTest {

    private static CodeTypes code;

    private static MessageChannels channels;

    @BeforeAll
    static void open() {
        code = SystemFixtureTypes.open();
        channels = new MessageChannels(code, new CallSiteCache(code));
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
