package de.kimmlingen.dddlens.domain.api;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Contract types")
class ContractTypesTest {

    private static final ContractMessage CHANGED = new ContractMessage("OrderPlaced", " ",
        "#/components/schemas/OrderPlacedPayload", null);

    @Test
    @DisplayName("an address without parameters matches only itself")
    void shouldMatchFixedAddress() {
        final AddressTemplate address = AddressTemplate.of(" shop.orders ");

        assertThat(address.templated()).isFalse();
        assertThat(address.matches("shop.orders")).isTrue();
        assertThat(address.matches("shop.orders.x")).isFalse();
        assertThat(address.matches(null)).isFalse();
    }

    @Test
    @DisplayName("a parameter of an address stands for one part without separators")
    void shouldMatchTemplate() {
        final AddressTemplate address = AddressTemplate.of("orders.{region}.placed");

        assertThat(address.parameters()).containsExactly("region");
        assertThat(address.matches("orders.eu.placed")).isTrue();
        assertThat(address.matches("orders.eu.west.placed")).isFalse();
        assertThat(address.matches("orders.eu:x.placed")).isFalse();
        assertThat(address.matches("orders..placed")).isFalse();
    }

    @Test
    @DisplayName("special characters of an address count literally")
    void shouldQuoteAddress() {
        assertThat(AddressTemplate.of("a+b/{id}").matches("a+b/7")).isTrue();
        assertThat(AddressTemplate.of("a+b/{id}").matches("aab/7")).isFalse();
    }

    @Test
    @DisplayName("a type carries a message by its name or the name of its schema, without the usual endings")
    void shouldRecogniseCarryingType() {
        assertThat(CHANGED.title()).isNull();
        assertThat(CHANGED.carriedBy("OrderPlacedEvent")).isTrue();
        assertThat(CHANGED.carriedBy("orderplaceddto")).isTrue();
        assertThat(CHANGED.carriedBy("OrderPlacedPayload")).isTrue();
        assertThat(CHANGED.carriedBy("OrderCancelled")).isFalse();
        assertThat(CHANGED.carriedBy(" ")).isFalse();
        assertThat(CHANGED.carriedBy("Events.OrderPlacedDto")).isTrue();
        assertThat(CHANGED.carriedBy("com.example.generated.OrderPlacedDto")).isTrue();
        assertThat(CHANGED.carriedBy("Outer$OrderPlacedMessage")).isTrue();
    }

    @Test
    @DisplayName("a channel tells its address and the types it carries")
    void shouldDescribeChannel() {
        final ContractChannel channel = new ContractChannel("orderEvents", AddressTemplate.of("shop.orders"), null, "",
            List.of(CHANGED));
        final ContractChannel open = new ContractChannel("open", null, null, null, null);

        assertThat(channel.hasAddress("shop.orders")).isTrue();
        assertThat(channel.carries("OrderPlaced")).isTrue();
        assertThat(channel.description()).isNull();
        assertThat(open.hasAddress("open")).isFalse();
        assertThat(open.messages()).isEmpty();
    }

    @Test
    @DisplayName("a specification sorts its channels and rejects a channel described twice")
    void shouldKeepChannelsUnique() {
        final ContractChannel b = new ContractChannel("b", null, null, null, List.of(CHANGED));
        final ContractChannel a = new ContractChannel("a", null, null, null, List.of(CHANGED));
        final ApiSpecification specification = new ApiSpecification("events", "asyncapi.yaml", null,
            List.of(b, a), List.of(new MessageOperation("send", MessageOperation.Direction.SEND, "a", null)));

        assertThat(specification.channels()).extracting(ContractChannel::name).containsExactly("a", "b");
        assertThat(specification.channel("b")).contains(b);
        assertThat(specification.messages()).containsExactly(CHANGED);
        assertThat(new ApiSpecification("http", "openapi.yaml", null).channels()).isEmpty();
        assertThatThrownBy(() -> new ApiSpecification("events", "x", null, List.of(a, a), null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("an operation needs a name and a channel; its direction can be reversed")
    void shouldValidateOperation() {
        assertThat(MessageOperation.Direction.SEND.reversed()).isEqualTo(MessageOperation.Direction.RECEIVE);
        assertThat(MessageOperation.Direction.RECEIVE.reversed()).isEqualTo(MessageOperation.Direction.SEND);
        assertThatThrownBy(() -> new MessageOperation(" ", MessageOperation.Direction.SEND, "a", null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MessageOperation("x", MessageOperation.Direction.SEND, null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AddressTemplate.of(" ")).isInstanceOf(IllegalArgumentException.class);
    }
}
