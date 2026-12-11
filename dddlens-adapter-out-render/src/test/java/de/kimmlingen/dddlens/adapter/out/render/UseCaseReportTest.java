package de.kimmlingen.dddlens.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;

import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.usecase.EntryKind;
import de.kimmlingen.dddlens.domain.usecase.EntryPoint;
import de.kimmlingen.dddlens.domain.usecase.HandoverDerivation.Handover;
import de.kimmlingen.dddlens.domain.usecase.HandoverDerivation.HandoverPath;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("UseCaseReport")
class UseCaseReportTest {

    @Test
    @DisplayName("Nennt je Kanal die Auslöser und die Übergaben vom Auslöser bis zum Sender")
    void shouldListTheHandoverPaths() {
        final EntryPoint place = entry("PlaceOrder");
        final EntryPoint reconcile = entry("Reconcile");
        final EntryPoint dispatch = entry("Dispatch");
        final List<String> out = new ArrayList<>();

        UseCaseReport.renderHandovers(List.of(new HandoverPath("orders.events", dispatch,
            List.of(new Handover("outbox", reconcile, dispatch), new Handover("pending", place, reconcile)),
            List.of(place))), Labels.of("de"), out);

        assertThat(out).containsSubsequence("## Übergabewege", "**Weg zu `orders.events`**",
            "1. Auslöser: PlaceOrder", "2. PlaceOrder → `pending` → Reconcile", "3. Reconcile → `outbox` → Dispatch",
            "4. Dispatch → `orders.events`");
    }

    @Test
    @DisplayName("Nennt einen Weg ohne Auslöser und die auf dem Weg serialisierten Typen")
    void shouldNameCirclesAndSerializedTypes() {
        final EntryPoint dispatch = entry("Dispatch");
        final List<String> out = new ArrayList<>();

        UseCaseReport.renderHandovers(List.of(new HandoverPath("orders.events", dispatch,
            List.of(new Handover("outbox", dispatch, dispatch)), List.of(),
            List.of(de.kimmlingen.dddlens.domain.model.TypeRef.of("com.example.OrderPlaced")))), Labels.of("de"), out);

        assertThat(out).contains("1. Auslöser: nur im Kreis, ohne Auslöser",
            "3. Dispatch → `orders.events` (serialisiert: OrderPlaced)");
    }

    @Test
    @DisplayName("Lässt den Abschnitt ohne Übergabewege weg")
    void shouldLeaveTheSectionOutWithoutPaths() {
        final List<String> out = new ArrayList<>();

        UseCaseReport.renderHandovers(List.of(), Labels.of("de"), out);

        assertThat(out).isEmpty();
    }

    private static EntryPoint entry(final String name) {
        return new EntryPoint(EntryKind.USE_CASE, TypeRef.of("com.example.application." + name), null, null);
    }
}
