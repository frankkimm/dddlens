package de.kimmlingen.dddlens.application.model.view;

import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.domain.deployment.Delivery;
import de.kimmlingen.dddlens.domain.deployment.DeliveryDefinition;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.Environment;
import de.kimmlingen.dddlens.domain.deployment.ImageRef;
import de.kimmlingen.dddlens.domain.deployment.PropertyValues;
import de.kimmlingen.dddlens.domain.deployment.Reachability;
import de.kimmlingen.dddlens.domain.deployment.Resource;
import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import de.kimmlingen.dddlens.domain.deployment.ResourceIcon;
import de.kimmlingen.dddlens.domain.deployment.ResourceTreeDrawing;
import de.kimmlingen.dddlens.domain.export.ExportedDeployment;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.source.SourceLocation;
import de.kimmlingen.dddlens.domain.system.ProcessLink;
import java.util.List;
import java.util.Map;

/** A workspace with deliveries in two environments, a definition, a catalogue and findings about them. */
public final class DeploymentSamples {

    private DeploymentSamples() {
    }

    private static Resource workload(final String tag) {
        return new Resource("Deployment", "apps", "order", "shop", Map.of("app", "order"), List.of("Secret/db"),
            "templates/deployment.yaml", new ResourceConcept.Workload(ImageRef.parse("example/order:" + tag), 2,
                Map.of("memory", "1Gi"), null, List.of(), List.of(), null, Map.of("app", "order"), false), "order")
            .at(4);
    }

    private static Delivery delivery(final String environment, final String version, final String tag) {
        return new Delivery("order-" + environment, new Delivery.ChartSource("https://github.com/example/shop.git",
            null, "main", "0123456789abcdef", "charts/order", "order", version, ""), null, "shop", environment, null,
            List.of("order"), Delivery.Rendering.RENDERED, null, List.of(workload(tag)));
    }

    /**
     * The workspace of {@link ViewSamples} with deliveries.
     *
     * @return the snapshot
     */
    public static WorkspaceSnapshot snapshot() {
        return snapshot(List.of());
    }

    /**
     * The workspace of {@link ViewSamples} with deliveries and a property read by the given places in the code.
     *
     * @param readers the places that read the property, {@code <class>#<member>}
     * @return the snapshot
     */
    public static WorkspaceSnapshot snapshot(final List<String> readers) {
        final DeploymentModel model = new DeploymentModel(List.of(new DeliveryDefinition("order-test",
            DeliveryDefinition.Kind.SINGLE, List.of(new DeliveryDefinition.Source("r", "main", "charts/order",
                List.of(), false, null)), "shop", null, null, new DeliveryDefinition.Origin(
                    "https://github.com/example/shop.git", "main", "apps/order.yaml", 3), null)),
            List.of(new Environment("test", List.of("test"), "shop", null), new Environment("prod", List.of("prod"),
                "shop", null)),
            List.of(delivery("test", "1.0.0", "2"), delivery("prod", "1.0.0", "1")),
            Map.of("Deployment", new ResourceIcon("Deployment", ResourceIcon.Origin.OFFICIAL, "<svg>big</svg>",
                "<svg>small</svg>", null)), null, null, null).withAnalyses(List.of(new PropertyValues("order",
                    "orders.queue", List.of(new PropertyValues.EnvironmentValue("test", "prod", "orders-test",
                        PropertyValues.Source.CONFIGURATION, "QUEUE", "ConfigMap/order queue", List.of(
                            new SourceLocation("https://github.com/example/shop.git", "main", null,
                                "env/test/values.yaml", 2)))), List.of("orders"), readers)), List.of(new Reachability.Reach(
                                    "order", "test", "Ingress/shop", List.of("shop.example.com"), "/", List.of(
                                        "GET /orders", "GET /api/orders/{orderId}"), true)), null);
        final Catalog catalog = new Catalog(List.of(new CatalogEntry(CatalogEntry.Kind.COMPONENT, "order", null,
            null, "team", "shop", null, null, null, Map.of("Wiki", "https://wiki.example.com/order"), null,
            null, null, null, "catalog-info.yaml"), new CatalogEntry(CatalogEntry.Kind.PRODUCT_SYSTEM, "shop", null,
                null, null, null, "sales", null, null, Map.of("Board", "https://wiki.example.com/shop"), null, null,
                null, null, "catalog-info.yaml"), new CatalogEntry(CatalogEntry.Kind.BUSINESS_AREA, "sales", null,
                null, null, null, null, null, null, Map.of("Handbook", "https://wiki.example.com/sales"), null,
                null, null, null, "catalog-info.yaml")),
            Map.of("order", "order"));
        final List<ResourceTreeDrawing> trees = model.placements().stream().map(placement -> ResourceTreeDrawing
            .of(model, placement.environment(), placement.application(), List.of())).toList();
        final ExportedSystem.Finding limits = new ExportedSystem.Finding("WARNING", "workload-without-limits",
            "order", "test order-test Deployment/order", "no limits");
        final ExportedSystem.Finding other = new ExportedSystem.Finding("INFO", "context-map", "order", null, "x");
        final ExportedSystem.Finding exposed = new ExportedSystem.Finding("WARNING",
            "management-endpoint-exposed", "order", "test Ingress/shop /", "management endpoints reachable");
        final ExportedSystem.Finding missing = new ExportedSystem.Finding("WARNING", "property-without-value",
            "order", "prod order orders.queue", "no value in prod");
        final ExportedSystem system = new ExportedSystem("system", 1, List.of(), List.of(), List.of(), List.of(),
            List.of(), List.of(), List.of(), List.of(), List.of(), List.of(limits, other, missing, exposed),
            List.of(new ProcessLink("order", "ordering", "Ordering", true, null, null, null, null)),
            new ExportedDeployment(model, trees, catalog));
        final WorkspaceSnapshot base = ViewSamples.snapshot();
        return new WorkspaceSnapshot(base.workspace(), base.applications(), system, base.stamps());
    }
}
