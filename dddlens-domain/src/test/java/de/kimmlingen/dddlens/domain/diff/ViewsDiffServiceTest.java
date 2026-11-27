package de.kimmlingen.dddlens.domain.diff;

import static de.kimmlingen.dddlens.domain.export.ExportFixtures.application;
import static org.assertj.core.api.Assertions.assertThat;

import de.kimmlingen.dddlens.domain.export.ExportedEdges;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedOperation;
import de.kimmlingen.dddlens.domain.export.ExportedViews;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Vergleich von Teilen, Anwendungsfällen und Schnittstellen")
class ViewsDiffServiceTest {

    private final ViewsDiffService service = new ViewsDiffService();

    @Test
    @DisplayName("erkennt einen neuen Anwendungsfall und eine neu erreichte Tabelle")
    void shouldFindNewUseCaseAndNewTable() {
        final ExportedModel from = model(List.of(useCase("app.PlaceOrder", endpoint("orders"))), List.of(),
            Map.of(), null);
        final ExportedModel to = model(List.of(useCase("app.PlaceOrder", endpoint("orders"), endpoint("lines")),
            useCase("app.CancelOrder")), List.of(), Map.of(), null);

        final ViewsDiff diff = service.compare(from, to, Map.of());

        assertThat(diff.useCases()).containsExactly(
            new ElementChange("app.PlaceOrder", ElementChange.Kind.CHANGED, List.of("TABLE:lines"), List.of()),
            new ElementChange("app.CancelOrder", ElementChange.Kind.ADDED, List.of(), List.of()));
        assertThat(diff.parts()).isEmpty();
        assertThat(diff.interfaces()).isEmpty();
        assertThat(diff.isEmpty()).isFalse();
    }

    @Test
    @DisplayName("erkennt entfallene Teile, verschobene Typen zwischen Teilen und neue Abhängigkeiten zwischen Teilen")
    void shouldFindChangedParts() {
        final ExportedModel from = model(List.of(), List.of(part("Ordering"), part("Billing"), part("Legacy")),
            Map.of("domain.Order", "Ordering", "domain.Invoice", "Ordering"), null);
        final ExportedModel to = model(List.of(), List.of(part("Ordering", "Billing"), part("Billing")),
            Map.of("domain.Order", "Ordering", "domain.Invoice", "Billing"), null);

        final ViewsDiff diff = service.compare(from, to, Map.of());

        assertThat(diff.parts()).containsExactly(
            new ElementChange("Ordering", ElementChange.Kind.CHANGED, List.of("part:Billing"),
                List.of("type:domain.Invoice")),
            new ElementChange("Billing", ElementChange.Kind.CHANGED, List.of("type:domain.Invoice"), List.of()),
            new ElementChange("Legacy", ElementChange.Kind.REMOVED, List.of(), List.of()));
    }

    @Test
    @DisplayName("ein nur verschobener Typ bleibt derselbe; neue Operationen und entfallene Schnittstellen zählen")
    void shouldFollowMovesAndCompareInterfaces() {
        final ExportedModel from = model(List.of(), List.of(part("Ordering")), Map.of("old.Order", "Ordering"),
            edges(api("api.OrdersApi", "place"), api("api.LegacyApi", "get")));
        final ExportedModel to = model(List.of(), List.of(part("Ordering")), Map.of("domain.Order", "Ordering"),
            edges(api("api.OrdersApi", "place", "cancel")));

        final ViewsDiff diff = service.compare(from, to, Map.of("old.Order", "domain.Order"));

        assertThat(diff.parts()).isEmpty();
        assertThat(diff.interfaces()).containsExactly(
            new ElementChange("api.OrdersApi", ElementChange.Kind.CHANGED, List.of("operation:cancel"), List.of()),
            new ElementChange("api.LegacyApi", ElementChange.Kind.REMOVED, List.of(), List.of("operation:get")));
        assertThat(service.compare(to, to, null).isEmpty()).isTrue();
    }

    private static ExportedModel model(final List<ExportedViews.UseCase> useCases,
            final List<ExportedViews.Partition> parts, final Map<String, String> typeParts,
            final ExportedEdges edges) {
        return new ExportedModel("state", 1, "0.1.0", "en", application(), List.of(), List.of(), List.of(), edges,
            new ExportedViews("BOUNDED_CONTEXT", parts, new TreeMap<>(typeParts), useCases, List.of(),
                List.of()));
    }

    private static ExportedViews.UseCase useCase(final String entry, final ExportedViews.Endpoint... endpoints) {
        return new ExportedViews.UseCase(entry, null, null, List.of(), null, null, List.of(), List.of(),
            List.of(endpoints), List.of(), List.of());
    }

    private static ExportedViews.Endpoint endpoint(final String table) {
        return new ExportedViews.Endpoint("TABLE", table, null, "WRITE");
    }

    private static ExportedViews.Partition part(final String name, final String... uses) {
        return new ExportedViews.Partition(name, null, null, null, null, 0, Arrays.stream(uses)
            .map(use -> new ExportedViews.PartitionUse(use, "USES", true, 1)).toList());
    }

    private static ExportedEdges.Interface api(final String type, final String... operations) {
        return new ExportedEdges.Interface(type, Arrays.stream(operations)
            .map(operation -> new ExportedOperation(operation, null, null)).toList());
    }

    private static ExportedEdges edges(final ExportedEdges.Interface... apis) {
        return new ExportedEdges(List.of(new ExportedEdges.Inbound("adapter.Controller", List.of(apis), List.of())),
            List.of(), List.of(), List.of(), List.of());
    }
}
