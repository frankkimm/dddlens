package de.kimmlingen.dddlens.domain.process;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("A step calling another system")
class StepCallTest {

    @Test
    @DisplayName("names the system with the simple name of its interface or the name of the channel")
    void shouldNameTheParticipantWithItsInterfaceOrChannel() {
        final StepCall api = new StepCall("order", "pay", "inventory", true, "com.acme.stock.StockApi",
            "com.acme.order.StockClient", false, "order");
        final StepCall channel = new StepCall("order", "pay", "ledger", false, "payments.booked", null, true, "order");
        final StepCall unknown = new StepCall("order", "pay", "bank", false, null, null, false, "order");

        assertThat(api.label()).isEqualTo("inventory (StockApi)");
        assertThat(channel.label()).isEqualTo("ledger (payments.booked)");
        assertThat(channel.client()).isEmpty();
        assertThat(unknown.label()).isEqualTo("bank");
        assertThat(unknown.targetName()).isEmpty();
    }

    @Test
    @DisplayName("sorts by process, step, system, interface, client and caller")
    void shouldSort() {
        final StepCall second = new StepCall("order", "ship", "bank", false, null, null, false, "order");
        final StepCall first = new StepCall("order", "pay", "inventory", true, "a.B", null, false, "order");
        final StepCall third = new StepCall("order", "ship", "bank", false, null, null, false, "payments");

        assertThat(List.of(third, second, first).stream().sorted()).containsExactly(first, second, third);
    }

    @Test
    @DisplayName("needs process, step, system and caller")
    void shouldRejectMissingParts() {
        assertThatThrownBy(() -> new StepCall(" ", "pay", "bank", false, null, null, false, "order"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StepCall("order", null, "bank", false, null, null, false, "order"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StepCall("order", "pay", "", false, null, null, false, "order"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StepCall("order", "pay", "bank", false, null, null, false, null))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
