package de.kimmlingen.dddlens.domain.history;

import static de.kimmlingen.dddlens.domain.export.ExportFixtures.application;
import static de.kimmlingen.dddlens.domain.export.ExportFixtures.type;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.kimmlingen.dddlens.domain.export.ExportFixtures;
import de.kimmlingen.dddlens.domain.export.ExportedEdges;
import de.kimmlingen.dddlens.domain.export.ExportedFinding;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedOperation;
import de.kimmlingen.dddlens.domain.export.ExportedRelation;
import de.kimmlingen.dddlens.domain.export.ExportedViews;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Kennzahlen eines Stands")
class MetricsCalculatorTest {

    private static final String BASE = ExportFixtures.BASE + ".";

    private final MetricsCalculator calculator = new MetricsCalculator();

    @Test
    @DisplayName("zählt Typen, Typen ohne Rolle, Befunde je Stufe, Aggregate, Ports, Adapter, Anwendungsfälle und Schnittstellen")
    void shouldCountAllKeyFigures() {
        final ExportedEdges edges = new ExportedEdges(
            List.of(new ExportedEdges.Inbound(BASE + "adapter.OrderController",
                List.of(new ExportedEdges.Interface(BASE + "api.OrdersApi",
                    List.of(new ExportedOperation("place", "POST", "/orders")))), List.of())),
            List.of(new ExportedEdges.Outbound(BASE + "adapter.PaymentClient", List.of(),
                List.of(new ExportedEdges.Interface(BASE + "api.PaymentApi", List.of())), List.of())),
            List.of(), List.of(), List.of());
        final ExportedViews views = new ExportedViews(null, List.of(), new TreeMap<>(),
            List.of(new ExportedViews.UseCase(BASE + "app.PlaceOrder", null, null, List.of(), null, null, null, null,
                null, null, null)), List.of(), List.of());
        final ExportedModel model = new ExportedModel("now", 1, "0.1.0", "en", application(),
            List.of(type("domain.Order", "DDD:AGGREGATE_ROOT"), type("domain.Line", "DDD:ENTITY"),
                type("domain.Amount", "DDD:VALUE_OBJECT"), type("domain.Customer", "DDD:AGGREGATE_ROOT"),
                type("app.PlaceOrder", "HEXAGONAL:PRIMARY_PORT"), type("app.Payments", "HEXAGONAL:SECONDARY_PORT"),
                type("adapter.OrderController", "HEXAGONAL:PRIMARY_ADAPTER"),
                type("adapter.PaymentClient", "HEXAGONAL:SECONDARY_ADAPTER"), type("util.Strings")),
            List.of(new ExportedRelation(BASE + "domain.Order", BASE + "domain.Line", "CONTAINS", null, "*"),
                new ExportedRelation(BASE + "domain.Line", BASE + "domain.Amount", "CONTAINS", null, "1"),
                new ExportedRelation(BASE + "domain.Order", BASE + "domain.Customer", "REFERENCES", null, "1")),
            List.of(new ExportedFinding("C", "DDDLENS-1", "ERROR", null, "m"),
                new ExportedFinding("C", "DDDLENS-2", "WARNING", null, "m"),
                new ExportedFinding("C", "DDDLENS-3", "WARNING", null, "m")),
            edges, views);

        final Metrics metrics = calculator.calculate(model);

        assertThat(metrics.types()).isEqualTo(9);
        assertThat(metrics.withoutRole()).isEqualTo(1);
        assertThat(metrics.findings()).containsExactly(Map.entry("ERROR", 1), Map.entry("WARNING", 2));
        assertThat(metrics.allFindings()).isEqualTo(3);
        assertThat(metrics.aggregates()).isEqualTo(2);
        assertThat(metrics.largestAggregate()).isEqualTo(3);
        assertThat(metrics.aggregateTypes()).isEqualTo(4);
        assertThat(metrics.ports()).isEqualTo(2);
        assertThat(metrics.adapters()).isEqualTo(2);
        assertThat(metrics.useCases()).isEqualTo(1);
        assertThat(metrics.interfaces()).isEqualTo(2);
    }

    @Test
    @DisplayName("liefert Nullen für einen Export ohne Typen, Kanten und Sichten, etwa in einem älteren Format")
    void shouldCountAnEmptyExport() {
        final Metrics metrics = calculator.calculate(ExportFixtures.model("old"));

        assertThat(metrics).isEqualTo(new Metrics(0, 0, new TreeMap<>(), 0, 0, 0, 0, 0, 0, 0));
    }

    @Test
    @DisplayName("ein Eintrag hat entweder Kennzahlen oder einen Grund, warum sie fehlen")
    void shouldRequireMetricsOrProblem() {
        final Revision revision = new Revision("0123456789abcdef", Instant.EPOCH, "Ann", "first");
        final Metrics metrics = new Metrics(1, 0, new TreeMap<>(), 0, 0, 0, 0, 0, 0, 0);

        assertThat(new HistoryEntry(revision, "1.0.0", metrics, null).comparable()).isTrue();
        assertThat(new HistoryEntry(null, null, metrics, null).working()).isTrue();
        final HistoryEntry unreadable = new HistoryEntry(revision, null, null, "format 0");
        assertThat(unreadable.comparable()).isFalse();
        assertThat(unreadable.working()).isFalse();
        assertThat(revision.shortId()).isEqualTo("0123456");
        assertThatThrownBy(() -> new HistoryEntry(revision, null, null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new HistoryEntry(revision, null, metrics, "both"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Revision(" ", Instant.EPOCH, null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(new Revision("abc", Instant.EPOCH, null, null).author()).isEmpty();
    }
}
