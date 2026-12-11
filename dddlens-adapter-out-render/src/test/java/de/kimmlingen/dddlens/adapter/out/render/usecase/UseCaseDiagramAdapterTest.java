package de.kimmlingen.dddlens.adapter.out.render.usecase;

import de.kimmlingen.dddlens.adapter.out.render.picture.Box;
import de.kimmlingen.dddlens.adapter.out.render.picture.ClassDiagram;
import de.kimmlingen.dddlens.adapter.out.render.picture.Edge;
import de.kimmlingen.dddlens.adapter.out.render.picture.Frame;
import de.kimmlingen.dddlens.adapter.out.render.picture.Item;
import de.kimmlingen.dddlens.adapter.out.render.picture.NomnomlWriter;
import de.kimmlingen.dddlens.adapter.out.render.picture.PlantUmlWriter;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.PartRef;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.usecase.AccessKind;
import de.kimmlingen.dddlens.domain.usecase.CallEdge;
import de.kimmlingen.dddlens.domain.usecase.Endpoint;
import de.kimmlingen.dddlens.domain.usecase.EndpointKind;
import de.kimmlingen.dddlens.domain.usecase.EntryKind;
import de.kimmlingen.dddlens.domain.usecase.EntryPoint;
import de.kimmlingen.dddlens.domain.usecase.OpenEnd;
import de.kimmlingen.dddlens.domain.usecase.OpenEndReason;
import de.kimmlingen.dddlens.domain.usecase.Participant;
import de.kimmlingen.dddlens.domain.usecase.Reach;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import de.kimmlingen.dddlens.domain.usecase.ViewLayer;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("UseCaseDiagramAdapter")
class UseCaseDiagramAdapterTest {

    private static final TypeRef CONTROLLER = TypeRef.of("com.example.in.OrdersController");
    private static final TypeRef USE_CASE = TypeRef.of("com.example.app.PlaceOrderUseCase");
    private static final TypeRef HANDLER = TypeRef.of("com.example.app.PlaceOrderHandler");
    private static final TypeRef ORDER = TypeRef.of("com.example.ordering.Order");
    private static final TypeRef INVOICE = TypeRef.of("com.example.billing.Invoice");
    private static final TypeRef NOTIFIER = TypeRef.of("com.example.app.Notifier");

    private static final ArchitectureModel MODEL = new ArchitectureModel(new TreeMap<>(), new TreeMap<>(), null, null,
        null);

    @Test
    @DisplayName("draws one frame per layer in order, frames per part inside, endpoints and open ends")
    void shouldDrawLayersPartsEndpointsAndOpenEnds() {
        final ClassDiagram picture = UseCaseDiagramAdapter.picture(view(), MODEL, Labels.of("en"), 15);

        assertThat(picture.family()).isEqualTo(ClassDiagram.Family.USE_CASE);
        assertThat(frames(picture.items())).extracting(Frame::title)
            .containsExactly("Callers", "Use case", "Application", "Domain", "Outbound ports", "Endpoints");
        final Frame domain = frames(picture.items()).get(3);
        assertThat(frames(domain.items())).extracting(Frame::title).containsExactly("Billing", "Ordering");
        assertThat(boxes(frames(picture.items()).get(5).items())).extracting(Box::name, Box::stereotype)
            .containsExactly(org.assertj.core.groups.Tuple.tuple("orders (W)", "Table"),
                org.assertj.core.groups.Tuple.tuple("PaymentClient → payment", "ExternalSystem"),
                org.assertj.core.groups.Tuple.tuple("orders.placed → Order events (OrderPlaced)", "Channel"));
        assertThat(boxes(picture.items())).extracting(Box::name).containsExactly(
            "open: Notifier – port without adapter");
        assertThat(edges(picture.items())).extracting(Edge::from, Edge::kind).contains(
            org.assertj.core.groups.Tuple.tuple(NOTIFIER.qualifiedName(), Edge.Kind.DEPENDS),
            org.assertj.core.groups.Tuple.tuple(USE_CASE.qualifiedName(), Edge.Kind.CALLS));
        assertThat(new NomnomlWriter().write(picture)).contains("#direction: right", "#.AF:visual=frame",
            "[<AF> Domain <<Layer>>|");
        assertThat(new PlantUmlWriter().write(picture)).contains("Domain");
    }

    @Test
    @DisplayName("condenses a layer above the limit and drops the edges to the boxes left out")
    void shouldCondenseALargeLayer() {
        final ClassDiagram picture = UseCaseDiagramAdapter.picture(view(), MODEL, Labels.of("de"), 1);

        final Frame domain = frames(picture.items()).stream().filter(frame -> frame.title().equals("Domäne"))
            .findFirst().orElseThrow();
        assertThat(boxes(domain.items())).extracting(Box::name).containsExactly("+ 1 weitere");
        assertThat(frames(domain.items())).extracting(Frame::title).containsExactly("Billing");
        assertThat(edges(picture.items())).extracting(Edge::to).doesNotContain(ORDER.qualifiedName());
    }

    private static UseCaseView view() {
        return new UseCaseView(new EntryPoint(EntryKind.USE_CASE, USE_CASE, null, List.of("place")), null,
            AccessKind.WRITE, List.of(
                new Participant(CONTROLLER, ViewLayer.INBOUND_ADAPTER, null, Reach.CALLER),
                new Participant(USE_CASE, ViewLayer.INBOUND_PORT, null, Reach.DIRECT),
                new Participant(HANDLER, ViewLayer.APPLICATION, null, Reach.DIRECT),
                new Participant(INVOICE, ViewLayer.DOMAIN, new PartRef("Billing", "b"), Reach.DIRECT),
                new Participant(ORDER, ViewLayer.DOMAIN, new PartRef("Ordering", "o"), Reach.DIRECT),
                new Participant(NOTIFIER, ViewLayer.OUTBOUND_PORT, null, Reach.DIRECT)),
            List.of(new CallEdge(CONTROLLER.qualifiedName(), USE_CASE.qualifiedName(), false),
                new CallEdge(USE_CASE.qualifiedName(), HANDLER.qualifiedName(), false),
                new CallEdge(HANDLER.qualifiedName(), ORDER.qualifiedName(), true),
                new CallEdge(HANDLER.qualifiedName(), INVOICE.qualifiedName(), false),
                new CallEdge(HANDLER.qualifiedName(), "TABLE:orders", false)),
            null, List.of(new Endpoint(EndpointKind.TABLE, "orders", null, AccessKind.WRITE),
                new Endpoint(EndpointKind.EXTERNAL_SYSTEM, "PaymentClient", "payment", null),
                new Endpoint(EndpointKind.CHANNEL, "orders.placed", "jms: OrderPlaced", null, false, "Order events")),
            List.of(new OpenEnd(NOTIFIER, OpenEndReason.PORT_WITHOUT_ADAPTER)), null);
    }

    private static List<Frame> frames(final List<Item> items) {
        return items.stream().filter(Frame.class::isInstance).map(Frame.class::cast).toList();
    }

    private static List<Box> boxes(final List<Item> items) {
        return items.stream().filter(Box.class::isInstance).map(Box.class::cast).toList();
    }

    private static List<Edge> edges(final List<Item> items) {
        return new ArrayList<>(items.stream().filter(Edge.class::isInstance).map(Edge.class::cast).toList());
    }
}
