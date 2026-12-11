package de.kimmlingen.dddlens.application.exploration.model.view;

import de.kimmlingen.dddlens.application.model.view.ViewSamples;
import de.kimmlingen.dddlens.domain.export.ExportedViews;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.application.model.view.ViewSamples.MAPPER;
import static de.kimmlingen.dddlens.application.model.view.ViewSamples.ORDER;
import static de.kimmlingen.dddlens.application.model.view.ViewSamples.ORDERS_API;
import static de.kimmlingen.dddlens.application.model.view.ViewSamples.PAY;
import static de.kimmlingen.dddlens.application.model.view.ViewSamples.PAYMENT_CLIENT;
import static de.kimmlingen.dddlens.application.model.view.ViewSamples.PLACE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("WorkspaceIndex")
class WorkspaceIndexTest {

    private final WorkspaceIndex index = WorkspaceIndex.of(ViewSamples.snapshot());

    @Test
    @DisplayName("knows the use cases a type takes part in and who starts a use case in another application")
    void shouldConnectTypesAndUseCases() {
        assertThat(index.useCases("order")).containsOnlyKeys(PLACE, ViewSamples.FIND);
        assertThat(index.useCases("unknown")).isEmpty();
        assertThat(index.occurrences("order", ORDER)).extracting(occurrence -> occurrence.useCase().id(),
            View.Occurrence::layer).containsExactly(tuple(PLACE, "DOMAIN"), tuple(ViewSamples.FIND, "DOMAIN"));
        assertThat(index.occurrences("order", MAPPER)).isEmpty();
        assertThat(index.startedBy("billing", PAY)).containsExactly(ElementRef.useCase("order", PLACE));
        assertThat(index.startedBy("order", PLACE)).isEmpty();
    }

    @Test
    @DisplayName("lists what reaches a target, directly and through a use case of another application")
    void shouldTellTheReach() {
        assertThat(index.reach(ElementRef.Kind.TABLE, "payments")).extracting(row -> row.application().id(),
            row -> row.useCase().id(), View.ReachRow::access, row -> row.via() == null ? null : row.via().id())
            .containsExactly(tuple("billing", PAY, "WRITE", null), tuple("order", PLACE, "WRITE", PAY));
        assertThat(index.reach(ElementRef.Kind.TABLE, "orders")).hasSize(2);
        assertThat(index.reach(ElementRef.Kind.CHANNEL, "orders.placed")).hasSize(1);
        assertThat(index.target(ElementRef.Kind.EXTERNAL, "bank")).isPresent();
        assertThat(index.target(ElementRef.Kind.TABLE, "unknown")).isEmpty();
        assertThat(WorkspaceIndex.target(new ExportedViews.Endpoint("DATABASE", "db", null, null)).kind())
            .isEqualTo(ElementRef.Kind.TABLE);
    }

    @Test
    @DisplayName("lists the offered and used interfaces with the other side and the callers")
    void shouldTellTheInterfaces() {
        assertThat(index.interfaces("order")).extracting(row -> row.ref().label(), View.InterfaceRow::offered,
            row -> row.other() == null ? null : row.other().id(), View.InterfaceRow::endpoints)
            .containsExactly(tuple("OrdersApi", true, null, 2), tuple("PaymentClient", false, "billing", 1));
        assertThat(index.callers("order", ORDERS_API)).containsExactly(
            new ElementRef(ElementRef.Kind.EXTERNAL, null, "frontend", "frontend"));
        assertThat(index.callers("order", PAYMENT_CLIENT)).isEmpty();
        assertThat(index.interfaces("billing")).isEmpty();
    }

    @Test
    @DisplayName("finds elements by name, exact and starting hits and code before targets first")
    void shouldSearch() {
        assertThat(index.search("o", 10)).isEmpty();
        assertThat(index.search(null, 10)).isEmpty();
        final List<ElementRef> hits = index.search("order", 50);
        assertThat(hits.getFirst()).isEqualTo(ElementRef.application("order"));
        assertThat(hits).contains(ElementRef.type("order", ORDER), new ElementRef(ElementRef.Kind.TABLE, null,
            "orders", "orders"));
        assertThat(index.search("Ordering", 5)).extracting(ElementRef::kind).containsExactly(ElementRef.Kind.PART);
        assertThat(index.search("order", 2)).hasSize(2);
    }

    @Test
    @DisplayName("groups the hits by kind with the role of types and counts the further types by application")
    void shouldGroupHits() {
        assertThat(index.searchGroups("o", 3)).isEmpty();
        final List<View.SearchGroup> groups = index.searchGroups("order", 2);

        assertThat(groups).extracting(View.SearchGroup::kind).containsSubsequence(ElementRef.Kind.APPLICATION,
            ElementRef.Kind.USE_CASE, ElementRef.Kind.TYPE, ElementRef.Kind.TABLE);
        final View.SearchGroup types = groups.stream().filter(group -> group.kind() == ElementRef.Kind.TYPE)
            .findFirst().orElseThrow();
        assertThat(types.hits()).hasSize(2);
        assertThat(types.hits().getFirst().ref()).isEqualTo(ElementRef.type("order", ORDER));
        assertThat(types.hits().getFirst().role()).isEqualTo("AGGREGATE_ROOT");
        assertThat(types.more()).isPositive();
        assertThat(types.moreIn()).extracting(View.SearchCount::application, View.SearchCount::count)
            .containsExactly(tuple("order", types.hits().size() + types.more()));
        assertThat(group(groups, ElementRef.Kind.APPLICATION).hits()).extracting(View.SearchHit::role,
            View.SearchHit::useCases).containsExactly(tuple(null, 2));
        assertThat(index.role("order", ORDER)).isEqualTo("AGGREGATE_ROOT");
        assertThat(index.role("order", "unknown")).isNull();
    }

    @Test
    @DisplayName("notes every kind of hit: roles of use cases and interfaces, classes of parts, use cases of targets")
    void shouldNoteEveryKindOfHit() {
        assertThat(group(index.searchGroups("place", 5), ElementRef.Kind.USE_CASE).hits())
            .extracting(View.SearchHit::role).containsExactly(index.role("order", PLACE));
        assertThat(group(index.searchGroups("OrdersApi", 5), ElementRef.Kind.INTERFACE).hits())
            .extracting(View.SearchHit::role).containsExactly(index.role("order", ORDERS_API));
        assertThat(group(index.searchGroups("Ordering", 5), ElementRef.Kind.PART).hits())
            .extracting(View.SearchHit::role, View.SearchHit::useCases).containsExactly(tuple("core", null));
        assertThat(group(index.searchGroups("Shared", 5), ElementRef.Kind.PART).hits())
            .extracting(View.SearchHit::role).containsExactly("COMMON");
        assertThat(group(index.searchGroups("orders", 5), ElementRef.Kind.TABLE).hits())
            .extracting(View.SearchHit::role, View.SearchHit::useCases).containsExactly(tuple(null, 2));
        assertThat(group(index.searchGroups("payments", 5), ElementRef.Kind.TABLE).hits())
            .extracting(View.SearchHit::useCases).containsExactly(2);
        assertThat(group(index.searchGroups("bank", 5), ElementRef.Kind.EXTERNAL).hits())
            .extracting(View.SearchHit::useCases).containsExactly(1);
    }

    private static View.SearchGroup group(final List<View.SearchGroup> groups, final ElementRef.Kind kind) {
        return groups.stream().filter(group -> group.kind() == kind).findFirst().orElseThrow();
    }
}
