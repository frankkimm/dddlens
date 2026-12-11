package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("AccessOverrideService")
class AccessOverrideServiceTest {

    private static final TypeRef PORT = TypeRef.of("com.example.OrderPort");

    private static final TypeRef ADAPTER = TypeRef.of("com.example.OrderAdapter");

    private final AccessOverrideService service = new AccessOverrideService();

    private static RimFacts.PortStep step(final String method, final Endpoint... endpoints) {
        return new RimFacts.PortStep(PORT, method, ADAPTER, List.of(), List.of(endpoints));
    }

    private static Endpoint table(final String name, final AccessKind access) {
        return new Endpoint(EndpointKind.TABLE, name, null, access);
    }

    @Test
    @DisplayName("takes the exception of a table before the access of the method before the derived access")
    void shouldTakeTheSetAccess() {
        final Endpoint client = new Endpoint(EndpointKind.EXTERNAL_SYSTEM, "Bank", null, null);
        final AccessOverrideService.Applied applied = service.apply(List.of(
                step("process", table("orders", AccessKind.READ), table("audit", AccessKind.READ),
                    table("customers", AccessKind.READ), client),
                step("lookup", table("orders", AccessKind.READ))),
            List.of(new AccessOverride("OrderPort.process", PORT, "process", ConfiguredAccess.WRITE,
                Map.of("customers", ConfiguredAccess.READ, "audit", ConfiguredAccess.NONE))));

        assertThat(applied.steps().getFirst().endpoints()).extracting(Endpoint::name, Endpoint::access,
            Endpoint::configured).containsExactly(tuple("orders", AccessKind.WRITE, true),
                tuple("customers", AccessKind.READ, true), tuple("Bank", AccessKind.UNKNOWN, false));
        assertThat(applied.steps().get(1).endpoints()).extracting(Endpoint::configured).containsExactly(false);
        assertThat(applied.findings()).isEmpty();
    }

    @Test
    @DisplayName("keeps the derived access of tables without setting and leaves the steps alone without settings")
    void shouldKeepTheDerivedAccess() {
        final List<RimFacts.PortStep> steps = List.of(step("process", table("orders", AccessKind.READ),
            table("lines", AccessKind.WRITE)));

        assertThat(service.apply(steps, List.of()).steps()).isEqualTo(steps);
        final AccessOverrideService.Applied applied = service.apply(steps, List.of(new AccessOverride(
            "OrderPort.process", PORT, "process", null, Map.of("orders", ConfiguredAccess.WRITE))));
        assertThat(applied.steps().getFirst().endpoints()).extracting(Endpoint::access, Endpoint::configured)
            .containsExactly(tuple(AccessKind.WRITE, true), tuple(AccessKind.WRITE, false));
    }

    @Test
    @DisplayName("reports a setting for an unknown method and for a table the method does not reach")
    void shouldReportSettingsWithoutEffect() {
        final AccessOverrideService.Applied applied = service.apply(List.of(step("process",
            table("orders", AccessKind.READ))), List.of(
                new AccessOverride("OrderPort.delete", PORT, "delete", ConfiguredAccess.WRITE, null),
                new AccessOverride("OrderPort.process", PORT, "process", null,
                    Map.of("archive", ConfiguredAccess.READ))));

        assertThat(applied.findings()).extracting(Finding::category, Finding::arguments).containsExactly(
            tuple(FindingCategory.ACCESS_WITHOUT_METHOD, List.of("OrderPort.delete")),
            tuple(FindingCategory.ACCESS_WITHOUT_TABLE, List.of("OrderPort.process", "archive")));
    }

    @Test
    @DisplayName("needs an access or tables and maps the settings to the access of an endpoint")
    void shouldValidateTheSetting() {
        assertThatThrownBy(() -> new AccessOverride("OrderPort.x", PORT, "x", null, Map.of()))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(ConfiguredAccess.READ.access()).isEqualTo(AccessKind.READ);
        assertThat(ConfiguredAccess.WRITE.access()).isEqualTo(AccessKind.WRITE);
        assertThat(ConfiguredAccess.NONE.access()).isNull();
        assertThat(new AccessOverride("OrderPort.x", PORT, "x", ConfiguredAccess.READ, null).accessTo("any"))
            .isEqualTo(ConfiguredAccess.READ);
    }
}
