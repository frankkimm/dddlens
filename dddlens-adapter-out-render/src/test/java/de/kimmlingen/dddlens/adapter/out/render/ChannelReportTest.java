package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.adapter.Destination;
import de.kimmlingen.dddlens.domain.adapter.Destination.Distribution;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Flow;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ChannelReport")
class ChannelReportTest {

    private static final TypeRef SENDER = TypeRef.of("com.example.Sender");

    @Test
    @DisplayName("lists named channels with key and values and the others as open")
    void shouldListChannels() {
        final List<String> out = new ArrayList<>();
        ChannelReport.render(List.of(
            new MessageChannel(null, Technology.ofLabel("jms"), Flow.OUT, SENDER, "forward"),
            new MessageChannel("orders", Technology.ofLabel("kafka"), Flow.IN, SENDER, null),
            new MessageChannel(null, Technology.ofLabel("jms"), Flow.OUT, SENDER, "send")
                .withConfiguration(new ConfigurationValue("orders.queue", Map.of("", "${ORDERS_QUEUE:orders}",
                    "dev", "dev.orders"))),
            new MessageChannel(null, Technology.ofLabel("jms"), Flow.IN, SENDER, "receive")
                .withConfiguration(ConfigurationValue.of("returns.queue"))), Labels.of("en"), out);

        assertThat(out).contains("## Channels", "### Open",
            "| `orders` | kafka | receives | `com.example.Sender` | – | – | – | – | code |",
            "- `com.example.Sender#forward` (jms, sends)");
        assertThat(String.join("\n", out)).contains("default: `${ORDERS_QUEUE:orders}` (environment variable); dev: "
            + "`dev.orders`", "`returns.queue` | not in the configuration files | – | – | configuration");
    }

    @Test
    @DisplayName("names the target with its subscription and the distribution per profile")
    void shouldNameTargetAndDistribution() {
        final List<String> out = new ArrayList<>();
        ChannelReport.render(List.of(new MessageChannel("stock", Technology.ofLabel("jms"), Flow.IN, SENDER, null)
            .withDestination(Destination.of("stock.events", Distribution.PUBLISH_SUBSCRIBE)
                .withSubscription("warehouse"))), Labels.of("de"), out);

        assertThat(String.join("\n", out)).contains("| `stock.events / warehouse` | Standard: an jedes Abonnement |");
    }

    @Test
    @DisplayName("writes the section in German and leaves it out without channels")
    void shouldTranslateAndLeaveOut() {
        final List<String> out = new ArrayList<>();
        ChannelReport.render(List.of(), Labels.of("de"), out);
        assertThat(out).isEmpty();

        ChannelReport.render(List.of(new MessageChannel(null, Technology.ofLabel("jms"), Flow.IN, SENDER, null)),
            Labels.of("de"), out);
        assertThat(out).contains("## Kanäle", "### Offen", "- `com.example.Sender` (jms, empfängt)");
    }
}
