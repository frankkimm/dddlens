package de.kimmlingen.dddlens.domain.adapter;

import de.kimmlingen.dddlens.domain.adapter.Destination.Distribution;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Destination")
class DestinationTest {

    private static final Destination.Choice ROUTING = new Destination.Choice(
        new ConfigurationValue("routing", Map.of("", "ANYCAST")), "MULTICAST", Distribution.PUBLISH_SUBSCRIBE,
        Distribution.POINT_TO_POINT);

    @Test
    @DisplayName("takes the distribution per profile from the value of the key it depends on")
    void shouldChooseDistributionPerProfile() {
        final Destination destination = new Destination(null, null, null, ROUTING);

        assertThat(destination.distribution()).containsExactly(Map.entry("", Distribution.POINT_TO_POINT));
        assertThat(destination.dependsOnProfile()).isFalse();

        final Destination configured = destination.withSetting(new ConfigurationValue("routing",
            Map.of("prod", "MULTICAST", "dev", "${ROUTING}")));

        assertThat(configured.distribution()).containsExactly(Map.entry("", Distribution.POINT_TO_POINT),
            Map.entry("prod", Distribution.PUBLISH_SUBSCRIBE));
        assertThat(configured.dependsOnProfile()).isTrue();
        assertThat(configured.choice().setting().values()).containsEntry("dev", "${ROUTING}");
    }

    @Test
    @DisplayName("splits values of the configuration into address and subscription where the technology joins both")
    void shouldSplitQualifiedNames() {
        final MessageChannel channel = MessageChannel.configured(new ConfigurationValue("events.in",
            Map.of("", "shop.events::billing", "prod", "shop.events.prod")), MessageChannel.Technology.ofLabel("jms"),
            MessageChannel.Flow.IN, de.kimmlingen.dddlens.domain.model.TypeRef.of("com.example.Listener"), "on")
            .withDestination(Destination.qualified("::"));

        assertThat(channel.knownNames()).contains("shop.events", "shop.events.prod")
            .doesNotContain("shop.events::billing");
        assertThat(channel.subscriptions()).containsExactly("billing");
        assertThat(Destination.qualified("::").subscriptionOf("shop.events::")).isNull();
        assertThat(Destination.of("x", null).addressOf("a::b")).isEqualTo("a::b");
    }

    @Test
    @DisplayName("keeps a fixed distribution and ignores values of other keys")
    void shouldKeepFixedDistribution() {
        final Destination fixed = Destination.of("prices", Distribution.PUBLISH_SUBSCRIBE).withSubscription(" ");

        assertThat(fixed.withSetting(new ConfigurationValue("routing", Map.of("", "x")))).isEqualTo(fixed);
        assertThat(fixed.subscription()).isNull();
        assertThat(new Destination(null, null, null, ROUTING).withSetting(new ConfigurationValue("other",
            Map.of("", "MULTICAST"))).distribution()).containsExactly(Map.entry("", Distribution.POINT_TO_POINT));
        assertThat(Destination.of(null, null).distributions()).isEmpty();
        assertThat(Distribution.PUBLISH_SUBSCRIBE.label()).isEqualTo("publish-subscribe");
    }
}
