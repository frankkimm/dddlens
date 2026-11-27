package de.kimmlingen.dddlens.adapter.out.render.picture;

import de.kimmlingen.dddlens.domain.diagram.LegendLayout;
import de.kimmlingen.dddlens.domain.model.Cardinality;
import java.util.List;

/**
 * Class diagrams for the tests of the writers.
 */
final class Pictures {

    private Pictures() {
    }

    /**
     * A domain diagram with a frame, boxes outside, every kind of edge and a divided legend.
     *
     * @param aggregatesLeft frames on the left
     * @param layout         arrangement of the legend
     * @return the diagram
     */
    static ClassDiagram domain(final boolean aggregatesLeft, final LegendLayout layout) {
        final List<Item> items = List.of(
            new Box("c.PlaceOrderCommand", "PlaceOrderCommand", "DC", "DomainCommand", List.of(), "in:app",
                "c.PlaceOrderCommand"),
            new Box("c.PlaceOrderUseCase", "PlaceOrderUseCase", "AS", "ApplicationService",
                List.of(List.of("+ OrderId execute(PlaceOrderCommand)")), "in:app", null),
            new Box("c.OrderService", "OrderService", "AS", "ApplicationService", List.of()),
            new Box("c.OrderRepository", "OrderRepository", "PP", "PrimaryPort", List.of(List.of(), List.of(
                "+ void save(Order)"))),
            new Frame("frame:c.Order", "Order", "AF", "Model", List.of(
                new Box("c.Order", "Order", "E", "Entity", List.of(List.of("lines: List<Line>"))),
                new Box("c.Line", "Line", "VO", "ValueObject", List.of()),
                new Edge("c.Order", "c.Line", Edge.Kind.CONTAINS, "lines", Cardinality.MANY))),
            new Edge("c.PlaceOrderCommand", "c.PlaceOrderUseCase", Edge.Kind.DEPENDS,
                "<<is processed by>> PlaceOrderHandler.execute"),
            new Edge("c.PlaceOrderUseCase", "c.OrderRepository", Edge.Kind.CALLS, null),
            new Edge("c.OrderService", "c.PlaceOrderUseCase", Edge.Kind.INHERITS, null),
            new Edge("c.OrderRepository", "frame:c.Order", Edge.Kind.DEPENDS, "<<provides>> find",
                Cardinality.OPTIONAL));
        final Legend legend = new Legend("Legend", "Roles", List.of(new Legend.Role("E", "Entity"),
            new Legend.Role("AS", "ApplicationService")), List.of(new Legend.Section("Layers",
                List.of("in — Inbound port", "app — Application")), new Legend.Section("Modules", List.of())),
            layout);
        return new ClassDiagram(ClassDiagram.Family.DOMAIN, "Shop – Domain", "dddlens 1.0",
            aggregatesLeft ? Layout.aggregatesLeft("layout hint") : Layout.DOWN, items, legend);
    }

    /**
     * An adapter diagram with an implementation and a composition.
     *
     * @return the diagram
     */
    static ClassDiagram adapter() {
        return new ClassDiagram(ClassDiagram.Family.ADAPTER, "Adapters", "", Layout.DOWN, List.of(
            new Box("x.OrdersApi", "OrdersApi", "API", "Api", List.of()),
            new Box("x.OrdersController", "OrdersController", "CT", "Controller", List.of(List.of("service: S"))),
            new Box("table:orders", "orders", "TB", "Table", List.of(List.of("id"))),
            new Edge("x.OrdersController", "x.OrdersApi", Edge.Kind.IMPLEMENTS, null),
            new Edge("x.OrdersController", "table:orders", Edge.Kind.CONTAINS, null),
            new Edge("x.OrdersController", "table:orders", Edge.Kind.CALLS, "writes")),
            new Legend("Legend", "", List.of(new Legend.Role("CT", "Controller")), null, null));
    }
}
