package de.kimmlingen.dddlens.application.model.view;

import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.domain.export.ExportedApplication;
import de.kimmlingen.dddlens.domain.export.ExportedEdges;
import de.kimmlingen.dddlens.domain.export.ExportedFinding;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedOperation;
import de.kimmlingen.dddlens.domain.export.ExportedRelation;
import de.kimmlingen.dddlens.domain.export.ExportedRole;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.export.ExportedType;
import de.kimmlingen.dddlens.domain.export.ExportedViews;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.process.ElementKind;
import de.kimmlingen.dddlens.domain.process.EventDefinition;
import de.kimmlingen.dddlens.domain.process.Process;
import de.kimmlingen.dddlens.domain.process.ProcessAssembly;
import de.kimmlingen.dddlens.domain.process.ProcessCode;
import de.kimmlingen.dddlens.domain.process.ProcessElement;
import de.kimmlingen.dddlens.domain.process.ProcessFacts;
import de.kimmlingen.dddlens.domain.process.ProcessModel;
import de.kimmlingen.dddlens.domain.process.ProcessParts;
import de.kimmlingen.dddlens.domain.process.Work;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import de.kimmlingen.dddlens.domain.workspace.OutputLocation;
import de.kimmlingen.dddlens.domain.workspace.ProjectSource;
import de.kimmlingen.dddlens.domain.workspace.RunRecord;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A small workspace for the tests of the views: order calls billing, both reach tables, order has parts, an open
 * end, a finding and a type without role; stock never ran and legacy failed.
 */
public final class ViewSamples {

    /** Folder of the workspace. */
    public static final Path ROOT = Path.of("ws").toAbsolutePath();

    public static final String ORDER = "com.example.order.domain.Order";
    public static final String ORDER_ID = "com.example.order.domain.OrderId";
    public static final String LINE = "com.example.order.domain.Line";
    public static final String MAPPER = "com.example.order.application.OrderMapper";
    public static final String SERVICE = "com.example.order.application.PlaceOrderService";
    public static final String PORT = "com.example.order.application.OrderPort";
    public static final String MARKED = "com.example.order.domain.Marked";
    public static final String CONTROLLER = "com.example.order.adapter.in.OrderController";
    public static final String PAYMENT_ADAPTER = "com.example.order.adapter.out.PaymentAdapter";
    public static final String PLACE = "com.example.order.application.port.in.PlaceOrderUseCase";
    public static final String FIND = "com.example.order.application.port.in.FindOrderUseCase";
    public static final String ORDERS_API = "com.example.order.api.OrdersApi";
    public static final String PAYMENT_CLIENT = "com.example.order.adapter.out.PaymentClient";
    public static final String PAY = "com.example.billing.application.PayService";
    public static final String JOB = "com.example.order.adapter.in.OrderJob";

    private ViewSamples() {
    }

    /**
     * Returns the snapshot of the workspace.
     *
     * @return the snapshot
     */
    public static WorkspaceSnapshot snapshot() {
        final Application order = application("order", true);
        final Application billing = application("billing", false);
        final Application stock = application("stock", false);
        final Application legacy = application("legacy", false);
        final Workspace workspace = new Workspace(ROOT.resolve("dddlens-workspace.yaml"),
            List.of(order, billing, stock, legacy));
        final Map<String, LoadedApplication> applications = new LinkedHashMap<>();
        applications.put("order", new LoadedApplication(order, orderModel(), ROOT.resolve("out/order/model.json"),
            Instant.parse("2026-11-20T08:00:00Z"), new RunRecord("order", true, null, null)));
        applications.put("billing", new LoadedApplication(billing, billingModel(),
            ROOT.resolve("out/billing/model.json"), Instant.parse("2026-11-20T08:01:00Z"), null));
        applications.put("stock", new LoadedApplication(stock, null, null, null, null));
        applications.put("legacy", new LoadedApplication(legacy, null, null, null,
            new RunRecord("legacy", false, FailureStage.BUILD, "exit code 1")));
        return new WorkspaceSnapshot(workspace, applications, system(), Map.of());
    }

    private static Application application(final String name, final boolean project) {
        return new Application(name, "1.0", project ? List.of()
            : List.of(ArtifactCoordinate.parse("com.example:" + name + ":1.0")), List.of(), ROOT.resolve(name + ".yaml"),
            new OutputLocation(ROOT.resolve("out/" + name), true), null, false, null, null,
            project ? new ProjectSource(ROOT.resolve(name), null, null, null) : null);
    }

    private static ExportedModel orderModel() {
        final List<ExportedType> types = List.of(
            type(ORDER, "DOMAIN", role("AGGREGATE_ROOT", "YAML_RULE", "rules[0]", Map.of("identityField", "id"))),
            type(ORDER_ID, "DOMAIN", role("IDENTITY", "YAML_RULE", "rules[1]", Map.of())),
            type(LINE, "DOMAIN", role("VALUE_OBJECT", "YAML_RULE", "rules[2]", Map.of())),
            type(MAPPER, "APPLICATION"),
            type(SERVICE, "APPLICATION", role("APPLICATION_SERVICE", "YAML_CLASS", "classes[0]", Map.of())),
            type(PORT, "APPLICATION", role("SECONDARY_PORT", "YAML_RULE", "rules[3]", Map.of())),
            type(MARKED, "DOMAIN", role("ENTITY", "JMOLECULES", "@Entity", Map.of())),
            type(PLACE, "APPLICATION", role("PRIMARY_PORT", "YAML_RULE", "rules[4]", Map.of())));
        final List<ExportedRelation> relations = List.of(
            new ExportedRelation(ORDER, ORDER_ID, "IDENTIFIED_BY", "id", "ONE"),
            new ExportedRelation(ORDER, LINE, "CONTAINS", "lines", "MANY"),
            new ExportedRelation(SERVICE, PORT, "USES", null, "ONE"),
            new ExportedRelation(PORT, ORDER, "MANAGES", null, "ONE"));
        final List<ExportedFinding> findings = List.of(
            new ExportedFinding("UNASSIGNED_IN_SCOPE", "DDDLENS-103", "WARNING", MAPPER, MAPPER + " has no role."),
            new ExportedFinding("SOMETHING", "DDDLENS-001", "ERROR", null, "Broken."));
        final ExportedEdges edges = new ExportedEdges(
            List.of(new ExportedEdges.Inbound(CONTROLLER, List.of(new ExportedEdges.Interface(ORDERS_API,
                List.of(new ExportedOperation("place", "POST", "/orders"),
                    new ExportedOperation("find", "GET", "/orders/{id}")))), List.of(PLACE))),
            List.of(new ExportedEdges.Outbound(PAYMENT_ADAPTER, List.of(PORT), List.of(new ExportedEdges.Interface(
                PAYMENT_CLIENT, List.of(new ExportedOperation("pay", "POST", "/payments")))), List.of())),
            List.of(new ExportedEdges.PersistenceType("com.example.order.adapter.out.OrderEntity", "orders")),
            List.of(), List.of());
        final Map<String, String> parts = new TreeMap<>(Map.of(ORDER, "Ordering", ORDER_ID, "Ordering", LINE,
            "Ordering", SERVICE, "Ordering", PORT, "Ordering", MAPPER, "Ordering", MARKED, "Shared"));
        final ExportedViews views = ExportedViews.of("bounded-context", List.of(
            new ExportedViews.Partition("Ordering", "ord", "REGULAR", "Taking orders", "core", 6,
                List.of(new ExportedViews.PartitionUse("Shared", null, false, 3))),
            new ExportedViews.Partition("Shared", null, "COMMON", null, null, 1, List.of())),
            parts, List.of(
                new ExportedViews.UseCase(PLACE, "USE_CASE", null, List.of("place"),
                    "com.example.order.application.PlaceOrderCommand", "WRITE", List.of(
                        new ExportedViews.Participant(CONTROLLER, "INBOUND_ADAPTER", null, "CALLER"),
                        new ExportedViews.Participant(PLACE, "INBOUND_PORT", "Ordering", "DIRECT"),
                        new ExportedViews.Participant(SERVICE, "APPLICATION", "Ordering", "DIRECT"),
                        new ExportedViews.Participant(ORDER, "DOMAIN", "Ordering", "DIRECT"),
                        new ExportedViews.Participant(PORT, "OUTBOUND_PORT", "Ordering", "DIRECT"),
                        new ExportedViews.Participant(PAYMENT_ADAPTER, "OUTBOUND_ADAPTER", null, "DIRECT")),
                    List.of(new ExportedViews.AggregateAccess(ORDER, "WRITE")),
                    List.of(new ExportedViews.Endpoint("TABLE", "orders", null, "WRITE"),
                        new ExportedViews.Endpoint("CHANNEL", "orders.placed", "JMS", "SEND"),
                        new ExportedViews.Endpoint("EXTERNAL_SYSTEM", "bank", null, "CALL")),
                    List.of(new ExportedViews.OpenEnd(MAPPER, "UNASSIGNED_TYPE")),
                    List.of(new ExportedViews.Continuation("billing", "PaymentClient", "CERTAIN", List.of(PAY))),
                    List.of(new ExportedViews.Edge(CONTROLLER, PLACE, false),
                        new ExportedViews.Edge(SERVICE, ORDER, false), new ExportedViews.Edge(SERVICE, PORT, false),
                        new ExportedViews.Edge(PORT, PAYMENT_ADAPTER, true),
                        new ExportedViews.Edge(PAYMENT_ADAPTER, "TABLE:orders", false),
                        new ExportedViews.Edge("com.example.order.application.Helper", ORDER, false)),
                    List.of(new ExportedViews.Step(SERVICE, "place", ORDER, "create", 31),
                        new ExportedViews.Step(SERVICE, "place", PORT, "save", 0),
                        new ExportedViews.Step("com.example.order.application.Helper", "run", ORDER, "check", 7))),
                new ExportedViews.UseCase(FIND, "USE_CASE", null, List.of("GET /orders/{id}"), null, "READ",
                    List.of(new ExportedViews.Participant(JOB, "INBOUND_ADAPTER", null, "CALLER"),
                        new ExportedViews.Participant(ORDER, "DOMAIN", null, "DIRECT")), List.of(),
                    List.of(new ExportedViews.Endpoint("TABLE", "orders", null, "READ")), List.of(), List.of())),
            List.of(new ExportedViews.Module("order-domain", "com.example:order-domain", true, "DOMAIN", false),
                new ExportedViews.Module("order-web", "com.example:order-web", false, null, false)),
            List.of(), List.of(
                new ExportedViews.Diagram("USE_CASE", "use-case-PlaceOrderUseCase", "Use case PlaceOrder", PLACE,
                    "use-cases/use-case-PlaceOrderUseCase.svg", "use-cases/use-case-PlaceOrderUseCase.plantuml.svg"),
                new ExportedViews.Diagram("SEQUENCE", "sequence-PlaceOrder", "Sequence PlaceOrder", PLACE, null,
                    "sequences/sequence-PlaceOrder.plantuml.svg"),
                new ExportedViews.Diagram("DOMAIN_PARTITION", "context-Ordering", "Context Ordering", "Ordering",
                    "domain/context-Ordering.svg", null),
                new ExportedViews.Diagram("MODULES", "modules", "Modules", null, "modules/modules.svg",
                    "modules/modules.plantuml.svg"),
                new ExportedViews.Diagram("ADAPTER_IN_DETAIL", "adapter-in-OrderController", "Adapter OrderController",
                    CONTROLLER, "adapters/adapter-in-OrderController.svg", null, null, List.of(ORDERS_API)),
                new ExportedViews.Diagram("ADAPTER_IN_DETAIL", "adapter-in-OrderJob", "Adapter OrderJob", JOB,
                    "adapters/adapter-in-OrderJob.svg", null),
                new ExportedViews.Diagram("ADAPTER_OUT_DETAIL", "adapter-out-Other", "Adapters Other",
                    PAYMENT_ADAPTER, "adapters/adapter-out-Other.svg", null, null, List.of(PORT))));
        return new ExportedModel("order", 1, "0.1.0", "en", new ExportedApplication("com.example.order", "1.2.3",
            List.of("domain..", "application.."), List.of(), "5f3e9a1c0d", false), types, relations, findings, edges,
            views);
    }

    private static ExportedModel billingModel() {
        final ExportedViews views = ExportedViews.of(null, List.of(), Map.of(), List.of(
            new ExportedViews.UseCase(PAY, "SERVICE", null, List.of("pay"), null, "WRITE",
                List.of(new ExportedViews.Participant(PAY, "APPLICATION", null, "DIRECT")), List.of(),
                List.of(new ExportedViews.Endpoint("TABLE", "payments", null, "WRITE")), List.of(), List.of())),
            List.of(), List.of());
        return new ExportedModel("billing", 1, "0.1.0", "en", new ExportedApplication("com.example.billing", null,
            List.of(), List.of(), null, false), List.of(type(PAY, "APPLICATION", role("APPLICATION_SERVICE",
                "YAML_RULE", "rules[0]", Map.of()))), List.of(), List.of(), null, views);
    }

    private static ExportedSystem system() {
        return new ExportedSystem("system", 1, List.of(
            new ExportedSystem.Participant("order", "application", null),
            new ExportedSystem.Participant("billing", "application", null),
            new ExportedSystem.Participant("frontend", "external", null),
            new ExportedSystem.Participant("bank", "external", null),
            new ExportedSystem.Participant("tax", "external", "planned")), List.of(
                new ExportedSystem.InterfaceLink("frontend", "order", ORDERS_API, null, "declared"),
                new ExportedSystem.InterfaceLink("order", "billing", null, PAYMENT_CLIENT, "derived"),
                new ExportedSystem.InterfaceLink("billing", "bank", null, null, "declared")), List.of(
                    new ExportedSystem.ContextLink("frontend", "order", "open-host-service", "declared"),
                    new ExportedSystem.ContextLink("order", "billing", "anticorruption-layer", "suggested")));
    }

    private static ExportedType type(final String name, final String layer, final ExportedRole... roles) {
        return new ExportedType(name, "CLASS", List.of(roles), layer, layer.substring(0, 1).toLowerCase(),
            name.contains(".domain.") ? "order-domain" : "order-app");
    }

    private static ExportedRole role(final String role, final String source, final String ref,
            final Map<String, String> details) {
        return new ExportedRole(role.equals("APPLICATION_SERVICE") || role.endsWith("_PORT") ? "HEXAGONAL" : "DDD",
            role, source, ref, 0, new TreeMap<>(details), List.of());
    }

    /**
     * The sample workspace whose application {@code order} has the process {@code shipping} with a step bound to
     * {@code com.acme.order.PickWorker}, a message and an error.
     *
     * @return the workspace
     */
    public static WorkspaceSnapshot withProcesses() {
        return withProcesses("com.acme.order.PickWorker");
    }

    /**
     * The sample workspace of {@link #withProcesses()} with another performer of the step {@code pick}.
     *
     * @param performer qualified name of the performing class
     * @return the workspace
     */
    public static WorkspaceSnapshot withProcesses(final String performer) {
        return withProcesses(performer, List.of());
    }

    /**
     * The sample workspace of {@link #withProcesses()} whose code deploys the model {@code shipping.bpmn}.
     *
     * @return the workspace
     */
    public static WorkspaceSnapshot withDeployedProcesses() {
        return withProcesses("com.acme.order.PickWorker", List.of(new ProcessCode.ProcessDeployment(TypeRef.of(
            "com.acme.order.Deployer"), List.of("shipping.bpmn"), List.of(), null)));
    }

    private static WorkspaceSnapshot withProcesses(final String performer,
            final List<ProcessCode.ProcessDeployment> deployments) {
        final WorkspaceSnapshot base = snapshot();
        final Process shipping = new Process("shipping", "Shipping", true, List.of(
            ProcessElement.of("pick", "Pick goods", ElementKind.SERVICE_TASK).withWork(new Work("shipping.pick",
                false, null, List.of(), null)),
            new ProcessElement("sent", "Parcel sent", ElementKind.INTERMEDIATE_THROW_EVENT, EventDefinition.MESSAGE,
                null, null, null, null, null, null, "Message_sent", null, null, null),
            new ProcessElement("failed", "Failed", ElementKind.END_EVENT, EventDefinition.ERROR, null, null, null,
                null, null, null, null, "Error_stock", null, null),
            ProcessElement.of("note", "Note", ElementKind.ANNOTATION)), List.of());
        final ProcessModel model = new ProcessModel(new ProcessModel.Origin("order", null), "shipping.bpmn",
            List.of(shipping), List.of(), List.of(), List.of(new ProcessParts.ProcessMessage("Message_sent",
                "parcel.sent", null)), List.of(new ProcessParts.ProcessError("Error_stock", "Stock", "NO_STOCK")), true,
            List.of(), "");
        final ProcessFacts facts = ProcessAssembly.assemble("order", List.of(model), new ProcessCode(List.of(
            new ProcessCode.Performer(TypeRef.of(performer), "pick", new ProcessCode.NamedValue(
                "shipping.pick", ProcessCode.TypeSource.LITERAL), ProcessCode.Performer.Kind.STEP)), deployments,
            List.of(), List.of(new ProcessCode.OpenPerformer(TypeRef.of("com.acme.order.Workers"), "open",
                "com/acme/order/Workers.java", 9, "registered through com.acme.tools.Jobs.open"))),
            new ArrayList<>());
        final Map<String, WorkspaceSnapshot.LoadedApplication> applications = new LinkedHashMap<>(
            base.applications());
        final WorkspaceSnapshot.LoadedApplication order = applications.get("order");
        final ExportedModel exported = order.model();
        applications.put("order", new WorkspaceSnapshot.LoadedApplication(order.application(), new ExportedModel(
            exported.label(), exported.formatVersion(), exported.generatorVersion(), exported.language(),
            exported.application(), exported.types(), exported.relations(), exported.findings(), exported.edges(),
            exported.views().withProcesses(facts)), order.exportFile(), order.exported(), order.record(),
            order.quick(), order.pending()));
        return new WorkspaceSnapshot(base.workspace(), applications, base.system(), base.stamps());
    }
}
