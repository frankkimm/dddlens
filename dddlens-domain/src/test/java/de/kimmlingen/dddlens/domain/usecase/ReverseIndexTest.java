package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.model.PartRef;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ReverseIndex")
class ReverseIndexTest {

    private static final TypeRef PLACE = TypeRef.of("com.example.PlaceOrder");
    private static final TypeRef FIND = TypeRef.of("com.example.FindOrder");

    @Test
    @DisplayName("names per table, external system and channel the use cases reaching it")
    void shouldTurnTheViewsAround() {
        final List<UseCaseView> views = List.of(view(PLACE, List.of(table("orders"), table("order_line"),
            new Endpoint(EndpointKind.CHANNEL, "orders.placed", null, null)), List.of()),
            view(FIND, List.of(table("orders")), List.of()));

        assertThat(ReverseIndex.of(views, EndpointKind.TABLE)).containsOnlyKeys("order_line", "orders");
        assertThat(ReverseIndex.of(views, EndpointKind.TABLE).get("orders")).containsExactly("FindOrder",
            "PlaceOrder");
        assertThat(ReverseIndex.of(views, EndpointKind.CHANNEL).get("orders.placed")).containsExactly("PlaceOrder");
        assertThat(ReverseIndex.any(views, EndpointKind.EXTERNAL_SYSTEM)).isFalse();
        assertThat(ReverseIndex.all(views)).containsKeys(EndpointKind.values());
    }

    @Test
    @DisplayName("names the use cases touching more than one part")
    void shouldNameUseCasesOverSeveralParts() {
        final List<UseCaseView> views = List.of(view(PLACE, List.of(), List.of(
            new Participant(TypeRef.of("com.example.Order"), ViewLayer.DOMAIN, new PartRef("Ordering", "o"),
                Reach.DIRECT),
            new Participant(TypeRef.of("com.example.Invoice"), ViewLayer.DOMAIN, new PartRef("Billing", "b"),
                Reach.DIRECT))), view(FIND, List.of(), List.of()));

        assertThat(ReverseIndex.severalParts(views)).containsOnlyKeys("PlaceOrder");
        assertThat(ReverseIndex.severalParts(views).get("PlaceOrder")).containsExactly("Billing", "Ordering");
    }

    private static Endpoint table(final String name) {
        return new Endpoint(EndpointKind.TABLE, name, null, AccessKind.READ);
    }

    private static UseCaseView view(final TypeRef entry, final List<Endpoint> endpoints,
            final List<Participant> participants) {
        return new UseCaseView(new EntryPoint(EntryKind.USE_CASE, entry, null, null), null, AccessKind.WRITE,
            participants, null, null, endpoints, null, null);
    }
}
