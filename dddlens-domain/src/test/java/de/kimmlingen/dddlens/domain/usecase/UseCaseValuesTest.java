package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.model.PartRef;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

@DisplayName("Values of the use case views")
class UseCaseValuesTest {

    private static final TypeRef USE_CASE = TypeRef.of("com.example.app.PlaceOrderUseCase");
    private static final TypeRef HANDLER = TypeRef.of("com.example.app.PlaceOrderHandler");

    @Test
    @DisplayName("names a view after its entry and sorts its operations without duplicates")
    void shouldNameEntryAndSortOperations() {
        final EntryPoint entry = new EntryPoint(EntryKind.USE_CASE, USE_CASE, null, List.of("b", "a", "b"));

        assertThat(entry.name()).isEqualTo("PlaceOrderUseCase");
        assertThat(entry.operations()).containsExactly("a", "b");
        assertThat(new EntryPoint(EntryKind.SERVICE, USE_CASE, null, null).operations()).isEmpty();
    }

    @Test
    @DisplayName("gives participants of a layer and the parts the view touches")
    void shouldGiveParticipantsOfLayerAndParts() {
        final UseCaseView view = new UseCaseView(new EntryPoint(EntryKind.USE_CASE, USE_CASE, null, null), null,
            AccessKind.WRITE, List.of(new Participant(USE_CASE, ViewLayer.INBOUND_PORT, new PartRef("Ordering", "o"),
                Reach.DIRECT), new Participant(HANDLER, ViewLayer.APPLICATION, new PartRef("Billing", "b"),
                Reach.DIRECT)), null, null, null, null, null);

        assertThat(view.in(ViewLayer.APPLICATION)).extracting(Participant::type).containsExactly(HANDLER);
        assertThat(view.parts()).containsExactly("Billing", "Ordering");
        assertThat(view.continuations()).isEmpty();
        final Continuation continuation = new Continuation("payment", "orders.placed", Certainty.ASYNC, null);
        assertThat(view.withContinuations(List.of(continuation)).continuations()).containsExactly(continuation);
    }

    @Test
    @DisplayName("keys endpoints by kind and name, sorts them and edges, and treats a missing access as unknown")
    void shouldKeyAndSortEndpointsAndEdges() {
        final Endpoint table = new Endpoint(EndpointKind.TABLE, "orders", null, AccessKind.WRITE);
        final Endpoint client = new Endpoint(EndpointKind.EXTERNAL_SYSTEM, "PaymentClient", "payment", null);

        assertThat(table.id()).isEqualTo("TABLE:orders");
        assertThat(client.access()).isEqualTo(AccessKind.UNKNOWN);
        assertThat(new TreeSet<>(List.of(client, table))).containsExactly(table, client);
        assertThat(new TreeSet<>(List.of(new CallEdge("b", "a", false), new CallEdge("a", "c", true),
            new CallEdge("a", "b", false)))).extracting(CallEdge::to).containsExactly("b", "c", "a");
    }

    @Test
    @DisplayName("selects entries by switch, names and writing")
    void shouldSelectEntries() {
        final TypeRef other = TypeRef.of("com.example.app.FindOrderUseCase");

        assertThat(UseCaseViewSettings.defaults().selects(USE_CASE, false)).isTrue();
        assertThat(UseCaseViewSettings.off().selects(USE_CASE, true)).isFalse();
        assertThat(new UseCaseViewSettings(true, UseCaseSelection.WRITING, null, null, 5).selects(USE_CASE, false))
            .isFalse();
        final UseCaseViewSettings named = new UseCaseViewSettings(true, null, new TreeSet<>(List.of(USE_CASE)),
            new TreeSet<>(List.of(other)), 5);
        assertThat(named.selects(USE_CASE, false)).isTrue();
        assertThat(named.selects(other, true)).isFalse();
        assertThat(named.selects(HANDLER, true)).isFalse();
        assertThat(named.named()).containsExactly(other, USE_CASE);
        assertThat(named.select()).isEqualTo(UseCaseSelection.ALL);
    }

    @Test
    @DisplayName("rejects missing components and a size limit of zero")
    void shouldRejectInvalidValues() {
        assertThatIllegalArgumentException().isThrownBy(() -> new UseCaseViewSettings(true, null, null, null, 0));
        assertThatNullPointerException().isThrownBy(() -> new Participant(USE_CASE, null, null, Reach.DIRECT));
        assertThatNullPointerException().isThrownBy(() -> new OpenEnd(null, OpenEndReason.NO_IMPLEMENTATION));
        assertThatNullPointerException().isThrownBy(() -> new AggregateAccess(USE_CASE, null));
        assertThatNullPointerException().isThrownBy(() -> new CallEdge(null, "a", false));
        assertThatNullPointerException().isThrownBy(() -> new UseCaseView(null, null, AccessKind.READ, null, null,
            null, null, null, null));
    }
}
