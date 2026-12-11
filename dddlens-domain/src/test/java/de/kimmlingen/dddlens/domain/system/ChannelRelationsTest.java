package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.adapter.Destination;
import de.kimmlingen.dddlens.domain.adapter.Destination.Distribution;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Flow;
import de.kimmlingen.dddlens.domain.api.AddressTemplate;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.api.ContractChannel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("ChannelRelations")
class ChannelRelationsTest {

    private static final MessageChannel.Technology JMS = MessageChannel.Technology.ofLabel("jms");
    private static final String EVENTS = "Shop events#orderEvents";
    private static final ApiSpecification SPEC = new ApiSpecification("Shop events", "events.yaml", null,
        List.of(new ContractChannel("orderEvents", AddressTemplate.of("shop.events"), "Order events", null,
            List.of())), List.of());

    private static MessageChannel sender(final Distribution... distribution) {
        final MessageChannel channel = MessageChannel.of("shop.events", JMS, Flow.OUT,
            TypeRef.of("com.example.Sender"), "send");
        return distribution.length == 0 ? channel : channel.withDestination(Destination.of(null, distribution[0]));
    }

    private static MessageChannel receiver(final String name) {
        return MessageChannel.of(name, JMS, Flow.IN, TypeRef.of("com.example.Listener"), "on")
            .withDestination(Destination.qualified("::"));
    }

    private static SystemContracts contracts(final String... applicationAndChannel) {
        final List<ChannelAssignment> assignments = new java.util.ArrayList<>();
        for (int i = 0; i < applicationAndChannel.length; i += 2) {
            assignments.add(new ChannelAssignment(applicationAndChannel[i], applicationAndChannel[i + 1],
                "Shop events", "orderEvents", ChannelAssignment.Basis.ADDRESS));
        }
        return new SystemContracts(Map.of("shop", List.of(SPEC)), assignments, null);
    }

    private static ChannelRelations.Result connect(final Map<String, List<MessageChannel>> channels,
            final SystemContracts contracts, final ExternalSystem... externals) {
        return new ChannelRelations().connect(channels, contracts, List.of(externals), (a, b) -> false);
    }

    @Test
    @DisplayName("connects a point-to-point sender with a receiver reading the address, without finding")
    void shouldConnectPointToPoint() {
        final ChannelRelations.Result result = connect(Map.of("shop", List.of(sender(Distribution.POINT_TO_POINT)),
            "billing", List.of(receiver("shop.events"))), contracts("shop", "shop.events", "billing", "shop.events"));

        assertThat(result.relations()).extracting(ChannelRelation::from, ChannelRelation::to,
            ChannelRelation::channel, ChannelRelation::contractChannel, ChannelRelation::subscription,
            ChannelRelation::basis).containsExactly(tuple("shop", "billing", "orderEvents", EVENTS, null,
                ChannelRelation.Basis.CONTRACT));
        assertThat(result.findings()).isEmpty();
    }

    @Test
    @DisplayName("connects a publishing sender with receivers reading their own queue, which the relation names")
    void shouldConnectPublishSubscribe() {
        final ChannelRelations.Result result = connect(Map.of("shop", List.of(sender(Distribution.PUBLISH_SUBSCRIBE)),
            "billing", List.of(receiver("shop.events::billing"))), contracts("shop", "shop.events", "billing",
                "shop.events::billing"), new ExternalSystem("audit-be", ExternalSystem.Kind.PARTNER, null)
                    .withChannels(null, List.of(new ChannelUse("orderEvents", "audit"))));

        assertThat(result.relations()).extracting(ChannelRelation::to, ChannelRelation::subscription,
            ChannelRelation::basis).containsExactly(tuple("audit-be", "audit", ChannelRelation.Basis.WORKSPACE),
                tuple("billing", "billing", ChannelRelation.Basis.CONTRACT));
        assertThat(result.findings()).isEmpty();
    }

    @Test
    @DisplayName("reports each incompatible pair of sender and receiver once, with the profiles concerned")
    void shouldReportIncompatibleDistribution() {
        final MessageChannel byProfile = sender().withDestination(new Destination(null, Map.of("",
            Distribution.POINT_TO_POINT, "prod", Distribution.PUBLISH_SUBSCRIBE), null));
        final ChannelRelations.Result result = connect(Map.of("shop", List.of(byProfile, sender(
            Distribution.POINT_TO_POINT)), "billing", List.of(receiver("shop.events::billing")), "stock",
            List.of(receiver("shop.events"))), contracts("shop", "shop.events", "billing", "shop.events::billing",
                "stock", "shop.events"));

        assertThat(result.findings()).extracting(SystemFinding::category, SystemFinding::subject).containsExactly(
            tuple(SystemFinding.Category.DISTRIBUTION_INCOMPATIBLE, EVENTS + " → billing"),
            tuple(SystemFinding.Category.DISTRIBUTION_INCOMPATIBLE, EVENTS + " → stock"));
        assertThat(result.findings().get(0).message()).contains("subscription billing", "profiles: default");
        assertThat(result.findings().get(1).message()).contains("reads the address itself", "profiles: prod");
    }

    @Test
    @DisplayName("reports several receivers at one point-to-point address and a sender nobody receives from")
    void shouldReportSharedAddressAndMissingReceiver() {
        final ChannelRelations.Result shared = connect(Map.of("shop", List.of(sender(Distribution.POINT_TO_POINT)),
            "billing", List.of(receiver("shop.events")), "stock", List.of(receiver("shop.events"))),
            contracts("shop", "shop.events", "billing", "shop.events", "stock", "shop.events"));
        final ChannelRelations.Result alone = connect(Map.of("shop", List.of(sender())),
            contracts("shop", "shop.events"));

        assertThat(shared.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.category()).isEqualTo(SystemFinding.Category.SHARED_POINT_TO_POINT);
            assertThat(finding.message()).startsWith("billing, stock read");
        });
        assertThat(alone.findings()).extracting(SystemFinding::category)
            .containsExactly(SystemFinding.Category.CHANNEL_WITHOUT_RECEIVER);
        assertThat(alone.relations()).isEmpty();
    }

    @Test
    @DisplayName("keeps a relation over a contract channel where the workspace declares another relationship, not one by name")
    void shouldKeepContractRelationsBesideDeclaredOnes() {
        final ExternalSystem audit = new ExternalSystem("audit-be", ExternalSystem.Kind.PARTNER, null)
            .withChannels(null, List.of(new ChannelUse("orderEvents", null)));
        final ChannelRelations.Result overContract = new ChannelRelations().connect(Map.of("shop",
            List.of(sender(Distribution.POINT_TO_POINT))), contracts("shop", "shop.events"), List.of(audit),
            (a, b) -> true);
        final ChannelRelations.Result byName = new ChannelRelations().connect(Map.of("shop", List.of(MessageChannel
            .of("orders", JMS, Flow.OUT, TypeRef.of("com.example.Sender"), "send")), "billing", List.of(MessageChannel
                .of("orders", JMS, Flow.IN, TypeRef.of("com.example.Listener"), "on"))), SystemContracts.NONE,
            List.of(), (a, b) -> true);

        assertThat(overContract.relations()).extracting(ChannelRelation::from, ChannelRelation::to)
            .containsExactly(tuple("shop", "audit-be"));
        assertThat(byName.relations()).isEmpty();
    }

    @Test
    @DisplayName("connects channels without contract by a shared name once, telling whether configuration gave it")
    void shouldConnectByName() {
        final MessageChannel configured = MessageChannel.configured(new ConfigurationValue("orders.in",
            Map.of("", "orders", "prod", "orders-prod")), JMS, Flow.IN, TypeRef.of("com.example.Listener"), "on");
        final ChannelRelations.Result result = connect(Map.of("shop", List.of(MessageChannel.of("orders", JMS,
            Flow.OUT, TypeRef.of("com.example.Sender"), "send")), "billing", List.of(configured)),
            SystemContracts.NONE);

        assertThat(result.relations()).extracting(ChannelRelation::channel, ChannelRelation::contractChannel,
            ChannelRelation::basis).containsExactly(tuple("orders", null, ChannelRelation.Basis.CONFIGURATION));
        assertThat(result.findings()).isEmpty();
    }
}
