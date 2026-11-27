package de.kimmlingen.dddlens.domain.correction;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.usecase.AccessOverride;
import de.kimmlingen.dddlens.domain.usecase.ConfiguredAccess;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("AccessPolicy")
class AccessPolicyTest {

    private static final String METHOD = "com.example.OrderPort.process";

    private static final TypeRef PORT = TypeRef.of("com.example.OrderPort");

    private final AccessPolicy policy = new AccessPolicy();

    private static AccessPolicy.Facts facts(final Set<String> tables, final AccessOverride existing) {
        return new AccessPolicy.Facts(METHOD, "orders", true, tables, existing);
    }

    private static ConfigurationChange.SetAccess change(final CorrectionPolicy.Decision decision) {
        assertThat(decision.accepted()).isTrue();
        return (ConfigurationChange.SetAccess) decision.change();
    }

    @Test
    @DisplayName("sets the access of the method if it reaches only the table, otherwise an exception for the table")
    void shouldSetTheMethodOrAnException() {
        assertThat(change(policy.decide("write", facts(Set.of("orders"), null))))
            .isEqualTo(new ConfigurationChange.SetAccess(METHOD, null, "write"));
        assertThat(change(policy.decide("read", facts(Set.of("orders", "audit"), null))))
            .isEqualTo(new ConfigurationChange.SetAccess(METHOD, "orders", "read"));
    }

    @Test
    @DisplayName("keeps the entry as written and changes an exception of the table instead of doubling it")
    void shouldChangeAnExistingSetting() {
        final AccessOverride exception = new AccessOverride("OrderPort.process", PORT, "process", null,
            Map.of("orders", ConfiguredAccess.READ));
        assertThat(change(policy.decide("write", facts(Set.of("orders"), exception))))
            .isEqualTo(new ConfigurationChange.SetAccess("OrderPort.process", "orders", "write"));
        final AccessOverride method = new AccessOverride("OrderPort.process", PORT, "process", ConfiguredAccess.READ,
            null);
        assertThat(change(policy.decide("none", facts(Set.of("orders"), method))))
            .isEqualTo(new ConfigurationChange.SetAccess("OrderPort.process", null, "none"));
    }

    @Test
    @DisplayName("removes the exception of the table, otherwise the access of the method")
    void shouldRemoveTheSetting() {
        final AccessOverride both = new AccessOverride("OrderPort.process", PORT, "process", ConfiguredAccess.WRITE,
            Map.of("orders", ConfiguredAccess.READ));
        assertThat(change(policy.decide(null, facts(Set.of("orders", "audit"), both))))
            .isEqualTo(new ConfigurationChange.SetAccess("OrderPort.process", "orders", null));
        final AccessOverride method = new AccessOverride("OrderPort.process", PORT, "process", ConfiguredAccess.WRITE,
            Map.of("audit", ConfiguredAccess.NONE));
        assertThat(change(policy.decide(null, facts(Set.of("orders", "audit"), method))))
            .isEqualTo(new ConfigurationChange.SetAccess("OrderPort.process", null, null));
    }

    @Test
    @DisplayName("rejects an unknown access, a table the method does not reach and removing a missing setting")
    void shouldReject() {
        assertThat(policy.decide("sometimes", facts(Set.of("orders"), null)).rejection())
            .isEqualTo(new Rejection(Rejection.Code.INVALID_ACCESS, "access"));
        assertThat(policy.decide("write", new AccessPolicy.Facts(METHOD, "orders", false, Set.of(), null))
            .rejection()).isEqualTo(new Rejection(Rejection.Code.ACCESS_NOT_REACHED, "method"));
        assertThat(policy.decide(null, facts(Set.of("orders"), null)).rejection())
            .isEqualTo(new Rejection(Rejection.Code.NO_ENTRY, "access"));
        final AccessOverride other = new AccessOverride("OrderPort.process", PORT, "process", null,
            Map.of("audit", ConfiguredAccess.NONE));
        assertThat(policy.decide(null, facts(Set.of("orders", "audit"), other)).rejection())
            .isEqualTo(new Rejection(Rejection.Code.NO_ENTRY, "access"));
        assertThatThrownBy(() -> new AccessPolicy.Facts(METHOD, " ", true, null, null))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
