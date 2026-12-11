package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Channel types of the system")
class ChannelTypesTest {

    private static final MessageChannel.Technology JMS = MessageChannel.Technology.ofLabel("jms");

    @Test
    @DisplayName("a channel use names the channel with or without its specification")
    void shouldSplitContractReference() {
        final ChannelUse plain = new ChannelUse(" orderEvents ", " ");
        final ChannelUse qualified = new ChannelUse("shop-events#orderEvents", "billing");

        assertThat(plain.specification()).isNull();
        assertThat(plain.channel()).isEqualTo("orderEvents");
        assertThat(plain.subscription()).isNull();
        assertThat(qualified.specification()).isEqualTo("shop-events");
        assertThat(qualified.channel()).isEqualTo("orderEvents");
        assertThatThrownBy(() -> new ChannelUse("", null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("a relation without contract rests on the name in the code")
    void shouldDefaultBasisToCodeName() {
        final ChannelRelation relation = new ChannelRelation("a", "b", "orders", JMS);

        assertThat(relation.basis()).isEqualTo(ChannelRelation.Basis.CODE_NAME);
        assertThat(relation.contractChannel()).isNull();
        assertThat(ChannelRelation.Basis.CODE_NAME.label()).isEqualTo("code-name");
    }

    @Test
    @DisplayName("relations over a contract channel are ordered by subscription as well")
    void shouldOrderBySubscription() {
        final ChannelRelation shared = new ChannelRelation("core", "billing", "orderEvents", JMS, "shop#orderEvents",
            null, ChannelRelation.Basis.CONTRACT);
        final ChannelRelation own = new ChannelRelation("core", "billing", "orderEvents", JMS, "shop#orderEvents",
            "billing", ChannelRelation.Basis.WORKSPACE);

        assertThat(List.of(own, shared).stream().sorted().toList()).containsExactly(shared, own);
        assertThatThrownBy(() -> new ChannelRelation("a", "a", "x", JMS)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("assignments are ordered by application and channel and tell their basis")
    void shouldOrderAssignments() {
        final ChannelAssignment second = new ChannelAssignment("core", "z", "shop", "orderEvents",
            ChannelAssignment.Basis.ADDRESS);
        final ChannelAssignment first = new ChannelAssignment("core", "a", "shop", "orderEvents",
            ChannelAssignment.Basis.MESSAGE_TYPE);

        assertThat(List.of(second, first).stream().sorted().toList()).containsExactly(first, second);
        assertThat(ChannelAssignment.Basis.MESSAGE_TYPE.label()).isEqualTo("message-type");
    }

    @Test
    @DisplayName("an external system keeps the channels it sends to and receives from")
    void shouldKeepChannelsOfExternalSystem() {
        final ExternalSystem partner = new ExternalSystem("billing-be", ExternalSystem.Kind.PARTNER, null);

        assertThat(partner.sends()).isEmpty();
        final ExternalSystem reading = partner.withChannels(null, List.of(new ChannelUse("orderEvents", null)));
        assertThat(reading.receives()).extracting(ChannelUse::channel).containsExactly("orderEvents");
        assertThat(reading.name()).isEqualTo("billing-be");
    }
}
