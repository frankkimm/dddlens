package de.kimmlingen.dddlens.application.exploration.service;

import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.ApplicationCard;
import de.kimmlingen.dddlens.application.exploration.model.view.DeploymentQuery;
import de.kimmlingen.dddlens.application.exploration.model.view.DeploymentView;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.ViewQuery;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceIndex;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.model.view.DeploymentSamples;
import de.kimmlingen.dddlens.application.model.view.ViewSamples;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.export.ExportedViews;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.process.StepCall;
import de.kimmlingen.dddlens.domain.system.ProcessLink;
import de.kimmlingen.dddlens.domain.workspace.SystemRunRecord;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.application.model.view.ViewSamples.MAPPER;
import static de.kimmlingen.dddlens.application.model.view.ViewSamples.MARKED;
import static de.kimmlingen.dddlens.application.model.view.ViewSamples.ORDER;
import static de.kimmlingen.dddlens.application.model.view.ViewSamples.ORDERS_API;
import static de.kimmlingen.dddlens.application.model.view.ViewSamples.PAY;
import static de.kimmlingen.dddlens.application.model.view.ViewSamples.PAYMENT_CLIENT;
import static de.kimmlingen.dddlens.application.model.view.ViewSamples.PLACE;
import static de.kimmlingen.dddlens.application.model.view.ViewSamples.ROOT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("ViewAssemblyService")
class ViewAssemblyServiceTest {

    /** Files of the last full run that exist. */
    private static final Set<Path> EXISTING = Set.of(ROOT.resolve("out/order/index.html"),
        ROOT.resolve("out/order/use-cases/use-case-PlaceOrderUseCase.svg"), ROOT.resolve("out/system/index.html"),
        ROOT.resolve("out/order/assignments.html"), ROOT.resolve("out/order/assignments.md"),
        ROOT.resolve("out/order/diagrams.md"));

    /** Markdown files of the output folder of the application order: a report under its own name, a diagram page. */
    private static final List<Path> ORDER_MARKDOWN = List.of(ROOT.resolve("out/order/assignments.md"),
        ROOT.resolve("out/order/diagrams.md"));

    private final TextFilePort files = new TextFilePort() {
        @Override
        public Optional<String> read(final Path file) {
            return Optional.empty();
        }

        @Override
        public Optional<Instant> modified(final Path file) {
            return EXISTING.contains(file.toAbsolutePath().normalize()) ? Optional.of(Instant.EPOCH) : Optional.empty();
        }

        @Override
        public List<Path> files(final Path directory, final String ending) {
            return directory.toAbsolutePath().normalize().equals(ROOT.resolve("out/order")) && ".md".equals(ending)
                ? ORDER_MARKDOWN : List.of();
        }

        @Override
        public List<Path> write(final Path directory, final List<Document> documents) {
            return List.of();
        }
    };

    private final ViewAssemblyService service = new ViewAssemblyService(files,
        (project, type) -> type.equals(ORDER) ? Optional.of(project.resolve("src/main/java/Order.java"))
            : Optional.empty());

    private final WorkspaceSnapshot snapshot = ViewSamples.snapshot();

    private final WorkspaceIndex index = WorkspaceIndex.of(snapshot);

    private View view(final ViewQuery query) {
        return service.assemble(snapshot, index, query);
    }

    @Nested
    @DisplayName("status and system")
    class StatusAndSystem {

        @Test
        @DisplayName("tells the outcome of the last run of each application")
        void shouldTellTheStates() {
            final View.Status status = (View.Status) view(new ViewQuery.Status());

            assertThat(status.open()).isTrue();
            assertThat(status.name()).isEqualTo("ws");
            assertThat(status.applications()).extracting(card -> card.ref().id(), ApplicationCard::state,
                ApplicationCard::hasModel).containsExactly(tuple("order", ApplicationCard.State.OK, true),
                    tuple("billing", ApplicationCard.State.OK, true),
                    tuple("stock", ApplicationCard.State.NEVER_RUN, false),
                    tuple("legacy", ApplicationCard.State.RUN_FAILED, false));
            final ApplicationCard order = status.applications().getFirst();
            assertThat(order.version()).isEqualTo("1.2.3");
            assertThat(order.revision()).isEqualTo("5f3e9a1");
            assertThat(order.metrics()).isEqualTo(new ApplicationCard.Metrics(8, 1, 2, 1, 1, 2));
            assertThat(status.applications().get(1).version()).isEqualTo("1.0");
            assertThat(status.applications().get(3)).extracting(ApplicationCard::failureStage,
                ApplicationCard::failureMessage).containsExactly("BUILD", "exit code 1");
            assertThat(service.closed().open()).isFalse();
        }

        @Test
        @DisplayName("sorts external participants into callers and called systems and lists the relations")
        void shouldShowTheSystem() {
            final View.System system = (View.System) view(new ViewQuery.System());

            assertThat(system.callers()).extracting(row -> row.ref().id()).containsExactly("frontend");
            assertThat(system.externals()).extracting(row -> row.ref().id(), View.ExternalRow::planned)
                .containsExactly(tuple("bank", false), tuple("tax", true));
            assertThat(system.relations()).extracting(row -> row.from().id(), row -> row.to().kind(),
                View.RelationRow::via).contains(tuple("frontend", ElementRef.Kind.APPLICATION, "OrdersApi"),
                    tuple("billing", ElementRef.Kind.EXTERNAL, null));
            assertThat(system.files()).extracting(ApplicationCard.FileLink::path).isEmpty();
            assertThat(system.outdated()).isNull();
        }

        @Test
        @DisplayName("gibt den Kästen der Systemzeichnung System, Titel und Farbe und legt die Legende dazu")
        void shouldColorTheBoxesBySystem() {
            final de.kimmlingen.dddlens.domain.system.SystemMembership billing =
                new de.kimmlingen.dddlens.domain.system.SystemMembership("billing", "Billing",
                    de.kimmlingen.dddlens.domain.system.SystemMembership.Origin.CATALOG,
                    de.kimmlingen.dddlens.domain.system.SystemColor.at(0));
            final de.kimmlingen.dddlens.domain.system.SystemMembership shop =
                new de.kimmlingen.dddlens.domain.system.SystemMembership("shop", "shop",
                    de.kimmlingen.dddlens.domain.system.SystemMembership.Origin.WORKSPACE,
                    de.kimmlingen.dddlens.domain.system.SystemColor.at(1));
            final ExportedSystem base = snapshot.system();
            final ExportedSystem system = new ExportedSystem(base.label(), base.formatVersion(), base.participants(),
                base.interfaceRelations(), base.contextRelations(), base.conceptLinks(), base.frontends(),
                base.channels(), base.contractChannels(), base.contractDetails(), base.channelLinks(),
                base.findings(), base.processLinks(), base.deployment(), base.apiContracts(),
                new de.kimmlingen.dddlens.domain.system.SystemGroups(List.of(billing, shop), java.util.Map.of(
                    de.kimmlingen.dddlens.domain.system.MemberRef.application("billing"), billing,
                    de.kimmlingen.dddlens.domain.system.MemberRef.external("bank"), billing,
                    de.kimmlingen.dddlens.domain.system.MemberRef.external("frontend"), shop)));
            final WorkspaceSnapshot grouped = new WorkspaceSnapshot(snapshot.workspace(), snapshot.applications(),
                system, snapshot.stamps());

            final View.System view = (View.System) service.assemble(grouped, WorkspaceIndex.of(grouped),
                new ViewQuery.System());

            assertThat(view.nodes()).filteredOn(node -> node.ref().label().equals("billing")).singleElement()
                .extracting(View.Node::system, View.Node::systemTitle, View.Node::systemColor)
                .containsExactly("billing", "Billing", "#0A47B5");
            assertThat(view.nodes()).filteredOn(node -> node.ref().label().equals("bank")).singleElement()
                .extracting(View.Node::systemColor).isEqualTo("#0A47B5");
            assertThat(view.nodes()).filteredOn(node -> node.ref().label().equals("frontend")).singleElement()
                .extracting(View.Node::systemColor).isEqualTo("#853D00");
            assertThat(view.nodes()).filteredOn(node -> node.ref().label().equals("tax")).singleElement()
                .extracting(View.Node::system).isNull();
            assertThat(view.systems()).containsExactly(
                new View.SystemLegendRow("billing", "Billing", "catalog", "#0A47B5"),
                new View.SystemLegendRow("shop", "shop", "workspace", "#853D00"),
                new View.SystemLegendRow(null, null, null, null));
            assertThat(((View.System) view(new ViewQuery.System())).systems()).isEmpty();
            assertThat(ViewAssemblyService.membership(system.groups(), ElementRef.application("order"))).isEmpty();
            assertThat(ViewAssemblyService.membership(system.groups(), new ElementRef(ElementRef.Kind.FRONTEND,
                "frontend", "frontend", "frontend"))).contains(shop);
            assertThat(ViewAssemblyService.membership(system.groups(), new ElementRef(ElementRef.Kind.EXTERNAL,
                null, "billing", "billing"))).isEmpty();
        }

        @Test
        @DisplayName("marks the overview as outdated when the last run of all applications could not make a new one")
        void shouldMarkTheOverviewAsOutdated() {
            final WorkspaceSnapshot failed = new WorkspaceSnapshot(snapshot.workspace(), snapshot.applications(),
                snapshot.system(), snapshot.stamps(), new SystemRunRecord(
                    false, "DDDLENS-003 the overview cannot be written"));
            final WorkspaceSnapshot made = new WorkspaceSnapshot(snapshot.workspace(), snapshot.applications(),
                snapshot.system(), snapshot.stamps(), new SystemRunRecord(
                    true, null));

            assertThat(((View.System) service.assemble(failed, WorkspaceIndex.of(failed), new ViewQuery.System()))
                .outdated()).isEqualTo("DDDLENS-003 the overview cannot be written");
            assertThat(((View.System) service.assemble(made, WorkspaceIndex.of(made), new ViewQuery.System()))
                .outdated()).isNull();
        }

        @Test
        @DisplayName("lists the findings of the system in their order, those about deliveries apart")
        void shouldListTheFindingsOfTheSystem() {
            final ExportedSystem system = new ExportedSystem("system", 1, null, null, null, null, null, List.of(),
                List.of(), List.of(), List.of(), List.of(
                    new ExportedSystem.Finding("error", "deployment-reference-missing", "", "definition",
                        "refers to a missing branch"),
                    new ExportedSystem.Finding("warning", "ambiguous-client", "order", "PaymentRestClient",
                        "matches interfaces of billing, stock"),
                    new ExportedSystem.Finding("info", "relation-without-kind", "", "order -> billing",
                        "neither declared nor suggested")));
            final WorkspaceSnapshot withFindings = new WorkspaceSnapshot(snapshot.workspace(),
                snapshot.applications(), system, snapshot.stamps());

            final View.System view = (View.System) service.assemble(withFindings, WorkspaceIndex.of(withFindings),
                new ViewQuery.System());

            assertThat(view.findings()).containsExactly(
                new View.SystemFindingRow("warning", "ambiguous-client", ElementRef.application("order"),
                    "PaymentRestClient", "matches interfaces of billing, stock"),
                new View.SystemFindingRow("info", "relation-without-kind", null, "order -> billing",
                    "neither declared nor suggested"));
            assertThat(view.deliveryFindings()).extracting(View.SystemFindingRow::category)
                .containsExactly("deployment-reference-missing");
        }

        @Test
        @DisplayName("shows a contract with providers, users and deviations and links it from relation and search")
        void shouldShowTheContracts() {
            final de.kimmlingen.dddlens.domain.api.ApiOperation pay = new de.kimmlingen.dddlens.domain.api
                .ApiOperation("Billing API", "pay", "POST", "/payments");
            final de.kimmlingen.dddlens.domain.api.ApiOperation refund = new de.kimmlingen.dddlens.domain.api
                .ApiOperation("Billing API", "refund", "POST", "/refunds");
            final de.kimmlingen.dddlens.domain.system.ApiContract contract =
                new de.kimmlingen.dddlens.domain.system.ApiContract(new de.kimmlingen.dddlens.domain.api
                    .ApiSpecification("Billing API", "specs/billing.yaml", List.of(pay, refund)), List.of(
                        new de.kimmlingen.dddlens.domain.system.ContractOrigin.Workspace("billing"),
                        new de.kimmlingen.dddlens.domain.system.ContractOrigin.Catalog("billing-api",
                            "catalog-info.yaml")), List.of(new de.kimmlingen.dddlens.domain.system
                                .ContractProvider("billing", true, true, List.of(new de.kimmlingen.dddlens.domain
                                    .system.OperationEndpoint(pay, new de.kimmlingen.dddlens.domain.api.ApiEndpoint(
                                        "billing", "POST", "/payments", "com.example.billing.PaymentsController",
                                        "pay"), de.kimmlingen.dddlens.domain.system.MatchStage.WITH_SERVER_BASE),
                                    new de.kimmlingen.dddlens.domain.system.OperationEndpoint(refund, null, null)))),
                List.of(new de.kimmlingen.dddlens.domain.system.ContractUser("order",
                    new de.kimmlingen.dddlens.domain.system.UseVia.Client(
                        de.kimmlingen.dddlens.domain.model.TypeRef.of(PAYMENT_CLIENT)), true, List.of(pay)),
                    new de.kimmlingen.dddlens.domain.system.ContractUser("order",
                        new de.kimmlingen.dddlens.domain.system.UseVia.ProcessStep("checkout", "Task_pay",
                            "PaymentClient"), false, List.of(pay)),
                    new de.kimmlingen.dddlens.domain.system.ContractUser("stock",
                        new de.kimmlingen.dddlens.domain.system.UseVia.Declaration(), true, List.of())),
                List.of(new de.kimmlingen.dddlens.domain.system.ContractDeviation(
                    de.kimmlingen.dddlens.domain.system.DeviationKind.OPERATION_WITHOUT_ENDPOINT, "billing",
                    "refund"), new de.kimmlingen.dddlens.domain.system.ContractDeviation(
                        de.kimmlingen.dddlens.domain.system.DeviationKind.UNUSED, "", "Billing API")));
            final ExportedSystem base = snapshot.system();
            final ExportedSystem system = new ExportedSystem(base.label(), base.formatVersion(), base.participants(),
                base.interfaceRelations(), base.contextRelations(), base.conceptLinks(), base.frontends(),
                base.channels(), base.contractChannels(), base.contractDetails(), base.channelLinks(),
                base.findings(), base.processLinks(), base.deployment(), List.of(contract));
            final WorkspaceSnapshot withContract = new WorkspaceSnapshot(snapshot.workspace(),
                snapshot.applications(), system, snapshot.stamps());
            final WorkspaceIndex index = WorkspaceIndex.of(withContract);

            final View.Specification view = (View.Specification) service.assemble(withContract, index,
                new ViewQuery.Specification("Billing API"));

            assertThat(view.provider()).isEqualTo(ElementRef.application("billing"));
            assertThat(view.providers()).containsExactly(new View.ContractProviderRow(ElementRef.application(
                "billing"), true, 1, 2, List.of("withServerBase")));
            assertThat(view.users()).extracting(View.ContractUserRow::via, View.ContractUserRow::through,
                View.ContractUserRow::declared).containsExactly(tuple("client", PAYMENT_CLIENT, true),
                    tuple("processStep", "checkout / Task_pay", false), tuple("declaration", "", true));
            assertThat(view.deviations()).extracting(View.ContractDeviationRow::kind, View.ContractDeviationRow::subject)
                .containsExactly(tuple("operationWithoutEndpoint", "refund"), tuple("unused", "Billing API"));
            assertThat(view.deviations().get(1).application()).isNull();
            assertThat(view.operations()).extracting(row -> row.ref().label()).containsExactly("pay", "refund");
            assertThat(view.operations().getFirst().endpoint().label()).isEqualTo("PaymentsController");
            assertThat(view.consumers()).isEmpty();

            final View.System overview = (View.System) service.assemble(withContract, index, new ViewQuery.System());
            assertThat(overview.specifications()).singleElement().satisfies(row -> {
                assertThat(row.provider()).isEqualTo(ElementRef.application("billing"));
                assertThat(row.consumers()).containsExactly(ElementRef.application("order"),
                    ElementRef.application("stock"));
            });
            assertThat(overview.relations()).filteredOn(row -> row.specification() != null)
                .extracting(row -> row.from().id() + " -> " + row.to().id()).containsExactly("order -> billing");

            final View.OperationDetail refundView = (View.OperationDetail) service.assemble(withContract, index,
                new ViewQuery.Operation("Billing API#refund"));
            assertThat(refundView.frontend()).isNull();
            assertThat(refundView.specification()).isEqualTo("Billing API");
            assertThat(refundView.row().endpoint()).isNull();
            assertThat(ViewAssemblyService.catalogSpecification(withContract, "billing-api").id())
                .isEqualTo("Billing API");
            assertThat(ViewAssemblyService.catalogSpecification(withContract, "other-api")).isNull();
            assertThat(index.search("refund", 10)).extracting(ElementRef::kind).contains(ElementRef.Kind.OPERATION);
            assertThat(index.search("Billing API", 10)).extracting(ElementRef::kind)
                .contains(ElementRef.Kind.SPECIFICATION);
        }

        @Test
        @DisplayName("keeps two versions of one interface apart in the views and the search")
        void shouldKeepTwoVersionsApart() {
            final ExportedSystem base = snapshot.system();
            final ExportedSystem system = new ExportedSystem(base.label(), base.formatVersion(), base.participants(),
                base.interfaceRelations(), base.contextRelations(), base.conceptLinks(), base.frontends(),
                base.channels(), base.contractChannels(), base.contractDetails(), base.channelLinks(),
                base.findings(), base.processLinks(), base.deployment(), List.of(version("1.0", "billing"),
                    version("2.0", "stock")));
            final WorkspaceSnapshot withContracts = new WorkspaceSnapshot(snapshot.workspace(),
                snapshot.applications(), system, snapshot.stamps());
            final WorkspaceIndex index = WorkspaceIndex.of(withContracts);

            final View.Specification first = (View.Specification) service.assemble(withContracts, index,
                new ViewQuery.Specification("Billing API 1.0"));
            final View.Specification second = (View.Specification) service.assemble(withContracts, index,
                new ViewQuery.Specification("Billing API 2.0"));

            assertThat(first.providers()).extracting(row -> row.application().id()).containsExactly("billing");
            assertThat(second.providers()).extracting(row -> row.application().id()).containsExactly("stock");
            final View.System overview = (View.System) service.assemble(withContracts, index, new ViewQuery.System());
            assertThat(overview.specifications()).extracting(row -> row.ref().id())
                .containsExactly("Billing API 1.0", "Billing API 2.0");
            assertThat(index.search("Billing API", 10)).filteredOn(ref -> ref.kind() == ElementRef.Kind.SPECIFICATION)
                .extracting(ElementRef::id).containsExactlyInAnyOrder("Billing API 1.0", "Billing API 2.0");
        }

        @Test
        @DisplayName("links an interface with each version of a specification of the same title")
        void shouldLinkTheInterfaceWithEachVersion() {
            final ExportedSystem base = snapshot.system();
            final ExportedSystem system = new ExportedSystem(base.label(), base.formatVersion(), base.participants(),
                base.interfaceRelations(), base.contextRelations(), base.conceptLinks(), base.frontends(),
                base.channels(), base.contractChannels(), base.contractDetails(), base.channelLinks(),
                base.findings(), base.processLinks(), base.deployment(), List.of(version("1.0", "order",
                    ORDERS_API), version("2.0", "order", ORDERS_API)));
            final WorkspaceSnapshot withContracts = new WorkspaceSnapshot(snapshot.workspace(),
                snapshot.applications(), system, snapshot.stamps());

            final View.Interface offered = (View.Interface) service.assemble(withContracts,
                WorkspaceIndex.of(withContracts), new ViewQuery.Interface("order", ORDERS_API));

            assertThat(offered.specifications()).extracting(ElementRef::id)
                .containsExactly("Billing API 1.0", "Billing API 2.0");
        }

        private static de.kimmlingen.dddlens.domain.system.ApiContract version(final String version,
                final String provider) {
            return version(version, provider, null);
        }

        private static de.kimmlingen.dddlens.domain.system.ApiContract version(final String version,
                final String provider, final String type) {
            final de.kimmlingen.dddlens.domain.api.ApiOperation pay = new de.kimmlingen.dddlens.domain.api
                .ApiOperation("Billing API", "pay", "POST", "/payments");
            final de.kimmlingen.dddlens.domain.api.ApiEndpoint endpoint = type == null ? null
                : new de.kimmlingen.dddlens.domain.api.ApiEndpoint(provider, "POST", "/payments", type, "pay", type);
            return new de.kimmlingen.dddlens.domain.system.ApiContract(new de.kimmlingen.dddlens.domain.api
                .ApiSpecification("Billing API", "specs/billing-" + version + ".yaml", List.of(pay), null, null, null,
                    null, version), List.of(new de.kimmlingen.dddlens.domain.system.ContractOrigin.Workspace(
                        provider)), List.of(new de.kimmlingen.dddlens.domain.system.ContractProvider(provider, true,
                            true, List.of(new de.kimmlingen.dddlens.domain.system.OperationEndpoint(pay, endpoint,
                                null)))), List.of(), List.of());
        }

        @Test
        @DisplayName("draws the system with arrows from user to used, labelled with the kind of relation")
        void shouldDrawTheSystem() {
            final View.System system = (View.System) view(new ViewQuery.System());

            assertThat(system.nodes()).extracting(View.Node::id, View.Node::style).containsExactly(
                tuple("frontend", "CALLER"), tuple("order", "APPLICATION"), tuple("billing", "APPLICATION"),
                tuple("stock", "APPLICATION"), tuple("legacy", "APPLICATION"), tuple("bank", "EXTERNAL"),
                tuple("tax", "PLANNED"));
            assertThat(system.edges()).extracting(View.Edge::from, View.Edge::to, View.Edge::label,
                View.Edge::dashed).containsExactlyInAnyOrder(tuple("frontend", "order", "OHS", false),
                    tuple("order", "billing", "ACL?", false), tuple("billing", "bank", null, false));
        }

        @Test
        @DisplayName("lists the channels of an application with values, types and their contract channel")
        void shouldShowTheChannels() {
            final de.kimmlingen.dddlens.domain.export.ExportedSystem system =
                new de.kimmlingen.dddlens.domain.export.ExportedSystem("system", 1, null, null, null, null, null,
                    java.util.List.of(new de.kimmlingen.dddlens.domain.export.ExportedSystem.Channel("order",
                        "orders.out", "kafka", "out", "com.example.order.Sender", "orders.out",
                        java.util.Map.of("prod", "orders-prod"), java.util.List.of("com.example.order.OrderPlaced"),
                        "Shop events", "orderEvents", "message-type", null),
                        new de.kimmlingen.dddlens.domain.export.ExportedSystem.Channel("billing", "invoices",
                            "jms", "in", null, null, null, null, null, null, null, null)),
                    java.util.List.of("Shop events#orderEvents"));
            final WorkspaceSnapshot withChannels = new WorkspaceSnapshot(snapshot.workspace(),
                snapshot.applications(), system, snapshot.stamps());

            final View.Channels channels = (View.Channels) service.assemble(withChannels,
                WorkspaceIndex.of(withChannels), new ViewQuery.Channels("order"));

            assertThat(channels.contractChannels()).containsExactly("Shop events#orderEvents");
            assertThat(channels.channels()).singleElement().satisfies(row -> {
                assertThat(row.adapter().id()).isEqualTo("com.example.order.Sender");
                assertThat(row.values()).containsExactly("prod: orders-prod");
                assertThat(row.messageTypes()).extracting(ElementRef::kind, ElementRef::label)
                    .containsExactly(tuple(ElementRef.Kind.TYPE, "OrderPlaced"));
                assertThat(row.contractChannel()).isEqualTo("Shop events#orderEvents");
                assertThat(row.basis()).isEqualTo("message-type");
            });
            assertThatThrownBy(() -> view(new ViewQuery.Channels("unknown"))).isInstanceOf(DddlensException.class);
        }

        @Test
        @DisplayName("shows a contract channel with senders, receivers with their queue, findings and search hits")
        void shouldShowTheContractChannel() {
            final String key = "Shop events#orderEvents";
            final de.kimmlingen.dddlens.domain.export.ExportedSystem system =
                new de.kimmlingen.dddlens.domain.export.ExportedSystem("system", 1, null, null, null, null, null,
                    java.util.List.of(new de.kimmlingen.dddlens.domain.export.ExportedSystem.Channel("order",
                        "shop.events", "jms", "out", "com.example.order.Sender", null, null, null, "Shop events",
                        "orderEvents", "address", null, java.util.List.of("prod: publish-subscribe"), null),
                        new de.kimmlingen.dddlens.domain.export.ExportedSystem.Channel("billing", "shop.events",
                            "jms", "in", null, null, null, null, "Shop events", "orderEvents", "address", null,
                            null, java.util.List.of("billing"))),
                    java.util.List.of(key),
                    java.util.List.of(new de.kimmlingen.dddlens.domain.export.ExportedSystem.ContractChannelDetail(
                        "Shop events", "orderEvents", "Order events", "Events of the orders", "shop.events",
                        java.util.List.of("OrderPlaced (OrderPlacedPayload)"), java.util.List.of("publish: send"))),
                    java.util.List.of(new de.kimmlingen.dddlens.domain.export.ExportedSystem.ChannelLink("order",
                        "billing", "orderEvents", "jms", key, "billing", "contract"),
                        new de.kimmlingen.dddlens.domain.export.ExportedSystem.ChannelLink("order", "audit",
                            "orderEvents", "jms", key, "audit-queue", "workspace")),
                    java.util.List.of(new de.kimmlingen.dddlens.domain.export.ExportedSystem.Finding("warning",
                        "shared-point-to-point", "order", key, "two receivers share a queue")));
            final String dispatch = "com.example.order.application.DispatchEvents";
            final java.util.Map<String, LoadedApplication> applications = new java.util.LinkedHashMap<>(
                snapshot.applications());
            final LoadedApplication order = applications.get("order");
            final ExportedModel model = order.model();
            applications.put("order", new LoadedApplication(order.application(), new ExportedModel(model.label(),
                model.formatVersion(), model.generatorVersion(), model.language(), model.application(),
                model.types(), model.relations(), model.findings(), model.edges(),
                model.views().withHandoverPaths(java.util.List.of(new ExportedViews.HandoverPath("shop.events",
                    dispatch, java.util.List.of(PLACE), java.util.List.of(new ExportedViews.Handover("outbox", PLACE,
                        dispatch)), java.util.List.of("com.example.order.api.OrderPlacedDto"))))),
                order.exportFile(), order.exported(), order.record(), order.quick(), order.pending()));
            final WorkspaceSnapshot withChannels = new WorkspaceSnapshot(snapshot.workspace(),
                applications, system, snapshot.stamps());
            final WorkspaceIndex index = WorkspaceIndex.of(withChannels);

            final View.ContractChannels list = (View.ContractChannels) service.assemble(withChannels, index,
                new ViewQuery.ContractChannels());
            final View.ContractChannel channel = (View.ContractChannel) service.assemble(withChannels, index,
                new ViewQuery.ContractChannel(key));

            assertThat(list.channels()).singleElement().satisfies(row -> {
                assertThat(row.title()).isEqualTo("Order events");
                assertThat(row.messages()).isEqualTo(1);
                assertThat(row.senders()).extracting(ElementRef::id).containsExactly("order");
                assertThat(row.receivers()).extracting(ElementRef::id).containsExactly("billing", "audit");
            });
            assertThat(channel.senders()).extracting(View.ChannelEnd::detail)
                .containsExactly("prod: publish-subscribe");
            assertThat(channel.receivers()).extracting(end -> end.participant().id(), View.ChannelEnd::detail)
                .containsExactly(tuple("billing", "billing"), tuple("audit", "audit-queue"));
            assertThat(channel.findings()).containsExactly("shared-point-to-point: two receivers share a queue");
            assertThat(channel.nodes()).extracting(View.Node::id, node -> node.ref().kind())
                .startsWith(tuple("channel", ElementRef.Kind.CONTRACT_CHANNEL));
            assertThat(channel.edges()).extracting(View.Edge::from, View.Edge::to).contains(tuple("channel", "end1"));
            assertThat(channel.edges()).hasSize(channel.senders().size() + channel.receivers().size());
            assertThat(channel.ways()).singleElement().satisfies(way -> {
                assertThat(way.sender().id()).isEqualTo(dispatch);
                assertThat(way.triggers()).extracting(ElementRef::id).containsExactly(PLACE);
                assertThat(way.handovers()).extracting(step -> step.table().id(), step -> step.writer().id(),
                    step -> step.reader().id()).containsExactly(tuple("outbox", PLACE, dispatch));
                assertThat(way.messageTypes()).extracting(ElementRef::kind, ElementRef::label)
                    .containsExactly(tuple(ElementRef.Kind.TYPE, "OrderPlacedDto"));
                assertThat(way.handovers()).extracting(step -> step.table().kind()).containsOnly(ElementRef.Kind.TABLE);
            });
            final View.UseCase place = (View.UseCase) service.assemble(withChannels, index,
                new ViewQuery.UseCase("order", PLACE));
            assertThat(place.ways()).singleElement().satisfies(way -> assertThat(way.channel().id())
                .isEqualTo("shop.events"));
            assertThat(index.search("OrderPlaced", 10)).extracting(ElementRef::kind, ElementRef::id)
                .containsExactly(tuple(ElementRef.Kind.MESSAGE, key));
            assertThat(index.search("order events", 10)).extracting(ElementRef::kind)
                .contains(ElementRef.Kind.CONTRACT_CHANNEL);
            assertThatThrownBy(() -> service.assemble(withChannels, index, new ViewQuery.ContractChannel("x#y")))
                .isInstanceOf(DddlensException.class);
            final View.System drawn = (View.System) service.assemble(withChannels, index, new ViewQuery.System());
            assertThat(drawn.edges()).contains(new View.Edge("order", "billing", "Order events", false));

            final de.kimmlingen.dddlens.domain.system.ContractChannelDrawing drawing =
                new de.kimmlingen.dddlens.domain.system.ContractChannelDrawing("Shop events", "orderEvents",
                    "Order events", "shop.events", java.util.List.of("OrderPlaced"), java.util.List.of(
                        new de.kimmlingen.dddlens.domain.system.ContractChannelDrawing.End("order", false,
                            "com.example.order.Sender", java.util.List.of("prod: publish-subscribe"))),
                    java.util.List.of(new de.kimmlingen.dddlens.domain.system.ContractChannelDrawing.End("audit",
                        true, null, java.util.List.of("audit-queue"))),
                    java.util.List.of(new de.kimmlingen.dddlens.domain.system.ContractChannelDrawing.Step("order",
                        PLACE, "outbox", dispatch),
                        new de.kimmlingen.dddlens.domain.system.ContractChannelDrawing.Step("order", dispatch, null,
                            "order")));
            final de.kimmlingen.dddlens.domain.export.ExportedSystem withDrawing =
                new de.kimmlingen.dddlens.domain.export.ExportedSystem("system", 1, null, null, null, null, null,
                    system.channels(), system.contractChannels(), java.util.List.of(
                        new de.kimmlingen.dddlens.domain.export.ExportedSystem.ContractChannelDetail("Shop events",
                            "orderEvents", "Order events", null, "shop.events", java.util.List.of("OrderPlaced"),
                            null, drawing)), system.channelLinks(), system.findings());
            final WorkspaceSnapshot drawnSnapshot = new WorkspaceSnapshot(snapshot.workspace(), applications,
                withDrawing, snapshot.stamps());
            final View.ContractChannel same = (View.ContractChannel) service.assemble(drawnSnapshot,
                WorkspaceIndex.of(drawnSnapshot), new ViewQuery.ContractChannel(key));
            assertThat(same.nodes()).extracting(View.Node::id, View.Node::title, View.Node::note, View.Node::style)
                .containsExactly(tuple("channel", "Order events", "shop.events · OrderPlaced", "ROOT"),
                    tuple("end0", "order", "Sender", "APPLICATION"), tuple("end1", "audit", null, "EXTERNAL"),
                    tuple("useCase0", ElementRef.simple(PLACE), null, "USE_CASE"),
                    tuple("useCase1", "DispatchEvents", null, "USE_CASE"));
            assertThat(same.edges()).extracting(View.Edge::from, View.Edge::to, View.Edge::label).containsExactly(
                tuple("end0", "channel", "prod: publish-subscribe"), tuple("channel", "end1", "audit-queue"),
                tuple("useCase0", "useCase1", "outbox"), tuple("useCase1", "end0", null));
        }

        @Test
        @DisplayName("draws the process map with a frame per application, performers, calls, started processes and messages")
        void shouldShowTheProcessMap() {
            final de.kimmlingen.dddlens.domain.export.ExportedSystem system =
                new de.kimmlingen.dddlens.domain.export.ExportedSystem("system", 1, null, null, null, null, null,
                    null, null, null, null, null, List.of(new ProcessLink("order", "ordering", "Ordering", true,
                        List.of("order", "billing"), List.of("stock"), List.of(new ProcessLink.Call("pay", "billing",
                            "billing", "billing"), new ProcessLink.Call("lost", "archive", null, null)),
                        List.of(new ProcessLink.Message("billed", "billing", "billing", ProcessLink.Basis.CODE))),
                        new ProcessLink("billing", "billing", "Billing", false, null, null, null, null)), null);
            final WorkspaceSnapshot withProcesses = new WorkspaceSnapshot(snapshot.workspace(),
                snapshot.applications(), system, snapshot.stamps());

            final View.ProcessMap map = (View.ProcessMap) service.assemble(withProcesses,
                WorkspaceIndex.of(withProcesses), new ViewQuery.ProcessMap());
            final View.ProcessMap empty = (View.ProcessMap) view(new ViewQuery.ProcessMap());

            assertThat(map.processes()).hasSize(2);
            // sorted by application: billing before order
            final View.ProcessMapRow ordering = map.processes().get(1);
            assertThat(ordering.process()).isEqualTo(new ElementRef(ElementRef.Kind.PROCESS, "order", "ordering",
                "Ordering"));
            assertThat(ordering.performers()).extracting(ElementRef::id).containsExactly("billing", "order");
            assertThat(ordering.starts()).extracting(ElementRef::id).containsExactly("billing");
            assertThat(ordering.missing()).containsExactly("archive");
            assertThat(ordering.messages()).extracting(View.ProcessMapMessage::message,
                message -> message.target().id(), View.ProcessMapMessage::basis)
                .containsExactly(tuple("billed", "billing", "code"));
            assertThat(map.processes().getFirst().deployed()).isFalse();
            assertThat(map.nodes()).extracting(View.Node::id, View.Node::group, View.Node::style).contains(
                tuple("app:order", null, "AGGREGATE"), tuple("order#ordering", "app:order", "ROOT"),
                tuple("billing#billing", "app:billing", "PLANNED"), tuple("box:stock", "app:stock", "APPLICATION"));
            assertThat(map.edges()).extracting(View.Edge::from, View.Edge::to, View.Edge::label, View.Edge::dashed)
                .containsExactly(tuple("order#ordering", "billing#billing", "call", false),
                    tuple("box:billing", "order#ordering", "performs", false),
                    tuple("box:billing", "box:stock", "calls", false),
                    tuple("box:order", "box:stock", "calls", false),
                    tuple("order#ordering", "billing#billing", "billed", true));
            assertThat(empty.processes()).isEmpty();
            assertThat(empty.nodes()).isEmpty();
        }

        @Test
        @DisplayName("draws an arrow from a process to each system its steps call, with interface or channel")
        void shouldDrawTheSystemsTheStepsCall() {
            final de.kimmlingen.dddlens.domain.export.ExportedSystem system =
                new de.kimmlingen.dddlens.domain.export.ExportedSystem("system", 1, null, null, null, null, null,
                    null, null, null, null, null, List.of(new ProcessLink("order", "ordering", "Ordering", true,
                        List.of("order"), List.of("stock", "audit"), null, null, null, List.of(new StepCall(
                            "ordering", "pick", "stock", true, "com.stock.StockApi", "com.order.StockClient", false,
                            "order"), new StepCall("ordering", "pick", "ledger", false, "booked", null, true,
                                "order")))), null);
            final WorkspaceSnapshot withProcesses = new WorkspaceSnapshot(snapshot.workspace(),
                snapshot.applications(), system, snapshot.stamps());

            final View.ProcessMap map = (View.ProcessMap) service.assemble(withProcesses,
                WorkspaceIndex.of(withProcesses), new ViewQuery.ProcessMap());

            assertThat(map.edges()).extracting(View.Edge::from, View.Edge::to, View.Edge::label)
                .containsExactly(tuple("order#ordering", "box:ledger", "booked"),
                    tuple("order#ordering", "box:stock", "StockApi"),
                    tuple("box:order", "box:audit", "calls"));
        }

        @Test
        @DisplayName("names contract channel and message types at the channel a use case sends to")
        void shouldNameContractChannelAtUseCase() {
            final de.kimmlingen.dddlens.domain.export.ExportedSystem system =
                new de.kimmlingen.dddlens.domain.export.ExportedSystem("system", 1, null, null, null, null, null,
                    java.util.List.of(new de.kimmlingen.dddlens.domain.export.ExportedSystem.Channel("order",
                        "orders.placed", "jms", "out", null, null, null,
                        java.util.List.of("com.example.order.OrderPlacedDto"), "Shop events", "orderEvents",
                        "message-type", null)),
                    java.util.List.of("Shop events#orderEvents"),
                    java.util.List.of(new de.kimmlingen.dddlens.domain.export.ExportedSystem.ContractChannelDetail(
                        "Shop events", "orderEvents", "Order events", null, null, null, null)), null, null);
            final WorkspaceSnapshot withChannels = new WorkspaceSnapshot(snapshot.workspace(),
                snapshot.applications(), system, snapshot.stamps());

            final View.UseCase useCase = (View.UseCase) service.assemble(withChannels,
                WorkspaceIndex.of(withChannels), new ViewQuery.UseCase("order", PLACE));

            assertThat(useCase.columns()).filteredOn(column -> column.key().equals("TARGETS"))
                .flatExtracting(View.Column::boxes).extracting(View.Box::label)
                .contains("orders.placed → Order events (OrderPlacedDto)", "orders");
        }
    }

    @Nested
    @DisplayName("application and types")
    class ApplicationAndTypes {

        @Test
        @DisplayName("shows parts, modules, use cases with callers, interfaces, tables, findings and files")
        void shouldShowTheApplication() {
            final View.Application application = (View.Application) view(new ViewQuery.Application("order"));

            assertThat(application.parts()).extracting(row -> row.ref().id(), View.PartRow::types,
                View.PartRow::useCases).containsExactly(tuple("Ordering", 6, 1), tuple("Shared", 1, 0));
            assertThat(application.modules()).extracting(View.ModuleRow::name, View.ModuleRow::layer)
                .containsExactly(tuple("order-domain", "DOMAIN"), tuple("order-web", null));
            assertThat(application.useCases()).extracting(row -> row.ref().label(), View.UseCaseRow::callers,
                View.UseCaseRow::openEnds).containsExactly(tuple("FindOrder", List.of("GET /orders/{id}"), 0),
                    tuple("PlaceOrder", List.of("place"), 1));
            assertThat(application.tables()).extracting(row -> row.ref().id(), View.TableRow::useCases)
                .containsExactly(tuple("orders", 2));
            assertThat(application.findings()).extracting(ApplicationCard.Finding::code)
                .containsExactlyInAnyOrder("DDDLENS-103", "DDDLENS-001");
            assertThat(application.files()).extracting(ApplicationCard.FileLink::path, ApplicationCard.FileLink::plantUml)
                .containsExactly(tuple("out/order/modules/modules.svg", "out/order/modules/modules.plantuml.svg"),
                    tuple("out/order/index.html", null), tuple("out/order/assignments.html", null),
                    tuple("out/order/assignments.md", null));
            final View.Application billing = (View.Application) view(new ViewQuery.Application("billing"));
            assertThat(billing.useCases().getFirst().callers()).containsExactly("pay", "order");
        }

        @Test
        @DisplayName("lists and draws the aggregates with members, repository, part and the use cases on them")
        void shouldShowTheAggregates() {
            final View.Application application = (View.Application) view(new ViewQuery.Application("order"));

            assertThat(application.aggregates()).singleElement().satisfies(row -> {
                assertThat(row.ref().id()).isEqualTo(ORDER);
                assertThat(row.part().id()).isEqualTo("Ordering");
                assertThat(row.repository().id()).isEqualTo(ViewSamples.PORT);
                assertThat(row.writing()).isEqualTo(1);
                assertThat(row.reading()).isZero();
                assertThat(row.members()).extracting(member -> member.ref().id(), View.AggregateMember::role,
                    View.AggregateMember::relation).containsExactlyInAnyOrder(
                        tuple(ViewSamples.ORDER_ID, "IDENTITY", "IDENTIFIED_BY"),
                        tuple(ViewSamples.LINE, "VALUE_OBJECT", "CONTAINS"));
            });
            assertThat(application.aggregateNodes()).extracting(View.Node::style)
                .containsExactly("AGGREGATE", "ROOT", "TYPE", "TYPE");
            assertThat(application.aggregateNodes()).filteredOn(node -> !"AGGREGATE".equals(node.style()))
                .extracting(View.Node::group).containsOnly("aggregate:" + ORDER);
            assertThat(application.aggregateEdges()).extracting(View.Edge::label, View.Edge::dashed)
                .containsExactlyInAnyOrder(tuple("id", false), tuple("lines", false));
            final View.Application billing = (View.Application) view(new ViewQuery.Application("billing"));
            assertThat(billing.aggregates()).isEmpty();
            assertThat(billing.aggregateNodes()).isEmpty();
        }

        @Test
        @DisplayName("shows an application without model export without its parts")
        void shouldShowAnApplicationWithoutModel() {
            final View.Application stock = (View.Application) view(new ViewQuery.Application("stock"));

            assertThat(stock.card().state()).isEqualTo(ApplicationCard.State.NEVER_RUN);
            assertThat(stock.useCases()).isEmpty();
            assertThatThrownBy(() -> view(new ViewQuery.Types("stock", null, null, null, null, null, false)))
                .isInstanceOf(DddlensException.class).hasMessageContaining("model export of stock");
            assertThatThrownBy(() -> view(new ViewQuery.Application("nope")))
                .isInstanceOf(DddlensException.class).extracting("code").isEqualTo(DddlensException.UNKNOWN_REFERENCE);
        }

        @Test
        @DisplayName("filters the types by name, role, source, layer, part and missing role")
        void shouldFilterTheTypes() {
            final View.Types all = (View.Types) view(new ViewQuery.Types("order", null, null, null, null, null,
                false));
            assertThat(all.total()).isEqualTo(8);
            assertThat(all.rows()).hasSize(8);
            assertThat(all.roles()).contains("AGGREGATE_ROOT", "IDENTITY");
            assertThat(all.sources()).containsExactly("JMOLECULES", "YAML_CLASS", "YAML_RULE");
            assertThat(all.parts()).containsExactly("Ordering", "Shared");

            assertThat(rows("order", "orderm", null, null, null, null, false)).containsExactly("OrderMapper");
            assertThat(rows("order", "ORD", null, null, null, null, false)).containsExactly("Order", "OrderId",
                "OrderMapper", "OrderPort", "PlaceOrderService", "PlaceOrderUseCase");
            assertThat(rows("order", null, "IDENTITY", null, null, null, false)).containsExactly("OrderId");
            assertThat(rows("order", null, null, "JMOLECULES", null, null, false)).containsExactly("Marked");
            assertThat(rows("order", null, null, null, "APPLICATION", "Ordering", false))
                .containsExactly("OrderMapper", "OrderPort", "PlaceOrderService");
            assertThat(rows("order", " ", null, null, null, null, true)).containsExactly("OrderMapper");
        }

        private List<String> rows(final String app, final String text, final String role, final String source,
                final String layer, final String part, final boolean withoutRole) {
            return ((View.Types) view(new ViewQuery.Types(app, text, role, source, layer, part, withoutRole))).rows()
                .stream().map(row -> row.ref().label()).toList();
        }
    }

    @Nested
    @DisplayName("part, use case and type")
    class Details {

        @Test
        @DisplayName("draws a part with its aggregate, members, use cases and lines, and its neighbours")
        void shouldShowAPart() {
            final View.Part part = (View.Part) view(new ViewQuery.Part("order", "Ordering"));

            assertThat(part.classification()).isEqualTo("core");
            assertThat(part.nodes()).extracting(View.Node::id, View.Node::style, View.Node::group).contains(
                tuple("aggregate:" + ORDER, "AGGREGATE", null), tuple(ORDER, "ROOT", "aggregate:" + ORDER),
                tuple(ViewSamples.ORDER_ID, "TYPE", "aggregate:" + ORDER), tuple(ViewSamples.PORT, "PORT", null),
                tuple(MAPPER, "TYPE", null), tuple("use-case:" + PLACE, "USE_CASE", null));
            assertThat(part.edges()).extracting(View.Edge::from, View.Edge::to, View.Edge::label, View.Edge::dashed)
                .contains(tuple(ORDER, ViewSamples.ORDER_ID, "id", false), tuple("use-case:" + PLACE, ORDER, "WRITE",
                    false), tuple("use-case:" + PLACE, ViewSamples.SERVICE, null, false),
                    tuple(ViewSamples.SERVICE, ViewSamples.PORT, null, true));
            assertThat(part.uses()).extracting(use -> use.ref().id(), View.PartUse::evidence)
                .containsExactly(tuple("Shared", 3));
            assertThat(part.useCases()).extracting(row -> row.ref().id()).containsExactly(PLACE);
            assertThat(part.files()).extracting(ApplicationCard.FileLink::label, ApplicationCard.FileLink::path)
                .containsExactly(tuple("Context Ordering", "out/order/domain/context-Ordering.svg"));
            final View.Part shared = (View.Part) view(new ViewQuery.Part("order", "Shared"));
            assertThat(shared.usedBy()).extracting(use -> use.ref().id()).containsExactly("Ordering");
            assertThatThrownBy(() -> view(new ViewQuery.Part("order", "Nope"))).isInstanceOf(DddlensException.class);
        }

        @Test
        @DisplayName("lays out a use case in columns with callers, open ends, targets and continuations")
        void shouldShowAUseCase() {
            final View.UseCase useCase = (View.UseCase) view(new ViewQuery.UseCase("order", PLACE));

            assertThat(useCase.part().id()).isEqualTo("Ordering");
            assertThat(useCase.input().label()).isEqualTo("PlaceOrderCommand");
            assertThat(useCase.columns()).extracting(View.Column::key, column -> column.boxes().stream()
                .map(View.Box::label).toList()).containsExactly(
                    tuple("CALLERS", List.of("place")), tuple("ENTRY", List.of("OrderController", "PlaceOrderUseCase")),
                    tuple("APPLICATION", List.of("PlaceOrderService", "OrderMapper")),
                    tuple("DOMAIN", List.of("Order")), tuple("EXIT", List.of("OrderPort", "PaymentAdapter")),
                    tuple("TARGETS", List.of("orders", "orders.placed", "bank")));
            assertThat(useCase.columns().get(2).boxes().get(1).open()).isTrue();
            assertThat(useCase.links()).as("lines only between boxes; a helper without box draws none")
                .extracting(link -> link.from().label() + " -> " + link.to().label(), View.Link::viaInterface)
                .containsExactly(tuple("OrderController -> PlaceOrderUseCase", false),
                    tuple("PlaceOrderService -> Order", false), tuple("PlaceOrderService -> OrderPort", false),
                    tuple("OrderPort -> PaymentAdapter", true), tuple("PaymentAdapter -> orders", false));
            assertThat(useCase.links().getLast().to().kind()).isEqualTo(ElementRef.Kind.TABLE);
            assertThat(useCase.calls()).extracting(call -> call.from().label() + "." + call.method() + " -> "
                + call.to().label() + "." + call.called(), View.UseCaseCall::line).containsExactly(
                    tuple("PlaceOrderService.place -> Order.create", 31),
                    tuple("PlaceOrderService.place -> OrderPort.save", 0));
            assertThat(useCase.continuations()).extracting(continuation -> continuation.application().id(),
                continuation -> continuation.useCases().getFirst().id()).containsExactly(tuple("billing", PAY));
            assertThat(useCase.files()).extracting(ApplicationCard.FileLink::label, ApplicationCard.FileLink::path,
                ApplicationCard.FileLink::plantUml).containsExactly(
                    tuple("Use case PlaceOrder", "out/order/use-cases/use-case-PlaceOrderUseCase.svg",
                        "out/order/use-cases/use-case-PlaceOrderUseCase.plantuml.svg"),
                    tuple("Sequence PlaceOrder", null, "out/order/sequences/sequence-PlaceOrder.plantuml.svg"));
            final View.UseCase pay = (View.UseCase) view(new ViewQuery.UseCase("billing", PAY));
            assertThat(pay.startedBy()).containsExactly(ElementRef.useCase("order", PLACE));
            assertThat(pay.columns().getFirst().boxes()).extracting(View.Box::label)
                .containsExactly("order · PlaceOrder", "pay");
            assertThatThrownBy(() -> view(new ViewQuery.UseCase("order", "x"))).isInstanceOf(DddlensException.class);
        }

        @Test
        @DisplayName("shows a type with roles, editability, part, use cases, relations, findings and source")
        void shouldShowAType() {
            final View.Type order = (View.Type) view(new ViewQuery.Type("order", ORDER));

            assertThat(order.roles()).extracting(View.RoleRow::role, View.RoleRow::sourceRef)
                .containsExactly(tuple("AGGREGATE_ROOT", "rules[0]"));
            assertThat(order.editable()).isTrue();
            assertThat(order.part().id()).isEqualTo("Ordering");
            assertThat(order.useCases()).hasSize(2);
            assertThat(order.relations()).extracting(View.RelationOfType::kind, View.RelationOfType::outgoing)
                .containsExactlyInAnyOrder(tuple("IDENTIFIED_BY", true), tuple("CONTAINS", true),
                    tuple("MANAGES", false));
            assertThat(order.source()).isEqualTo(new View.SourceInfo(true,
                ROOT.resolve("order").resolve("src/main/java/Order.java").toString(), null));

            assertThat(((View.Type) view(new ViewQuery.Type("order", MARKED))).editable()).isFalse();
            assertThat(((View.Type) view(new ViewQuery.Type("order", MAPPER))).findings()).hasSize(1);
            assertThat(((View.Type) view(new ViewQuery.Type("order", MAPPER))).source().reason())
                .isEqualTo("NOT_FOUND");
            assertThat(((View.Type) view(new ViewQuery.Type("billing", PAY))).source().reason())
                .isEqualTo("NO_PROJECT");
            assertThatThrownBy(() -> view(new ViewQuery.Type("order", "x"))).isInstanceOf(DddlensException.class);
        }

        @Test
        @DisplayName("shows an adapter outside the scope without roles instead of rejecting it")
        void shouldShowAnAdapterOutsideTheScope() {
            final View.Type adapter = (View.Type) view(new ViewQuery.Type("order", ViewSamples.PAYMENT_ADAPTER));
            final View.Type inbound = (View.Type) view(new ViewQuery.Type("order", ViewSamples.CONTROLLER));
            final View.Type client = (View.Type) view(new ViewQuery.Type("order", PAYMENT_CLIENT));

            assertThat(adapter.roles()).isEmpty();
            assertThat(adapter.kind()).isEqualTo("CLASS");
            assertThat(inbound.ref().id()).isEqualTo(ViewSamples.CONTROLLER);
            assertThat(client.ref().id()).isEqualTo(PAYMENT_CLIENT);
        }

        @Test
        @DisplayName("shows the diagram of the adapters at the port they implement and of a caller without interface "
            + "at its use case")
        void shouldShowAdapterDiagramsAtPortAndUseCase() {
            final View.Type port = (View.Type) view(new ViewQuery.Type("order", ViewSamples.PORT));
            final View.UseCase place = (View.UseCase) view(new ViewQuery.UseCase("order", PLACE));
            final View.UseCase find = (View.UseCase) view(new ViewQuery.UseCase("order", ViewSamples.FIND));

            assertThat(port.files()).extracting(ApplicationCard.FileLink::label).containsExactly("Adapters Other");
            assertThat(place.files()).extracting(ApplicationCard.FileLink::label)
                .doesNotContain("Adapter OrderController");
            assertThat(find.files()).extracting(ApplicationCard.FileLink::label).containsExactly("Adapter OrderJob");
        }
    }

    @Nested
    @DisplayName("reach, interface and search")
    class Across {

        @Test
        @DisplayName("lists what reaches a target, also an unknown one")
        void shouldShowTheReach() {
            final View.Reach payments = (View.Reach) view(new ViewQuery.Reach(ElementRef.Kind.TABLE, "payments"));
            assertThat(payments.rows()).hasSize(2);
            final View.Reach unknown = (View.Reach) view(new ViewQuery.Reach(ElementRef.Kind.CHANNEL, "x"));
            assertThat(unknown.ref().id()).isEqualTo("x");
            assertThat(unknown.rows()).isEmpty();
        }

        @Test
        @DisplayName("shows the operations of an interface with the use cases they start and the other side")
        void shouldShowTheInterfaces() {
            final View.Interface offered = (View.Interface) view(new ViewQuery.Interface("order", ORDERS_API));
            assertThat(offered.offered()).isTrue();
            assertThat(offered.operations()).extracting(View.Operation::name, operation -> operation.useCase() == null
                ? null : operation.useCase().id()).containsExactly(tuple("place", PLACE),
                    tuple("find", ViewSamples.FIND));
            assertThat(offered.callers()).extracting(ElementRef::id).containsExactly("frontend");
            assertThat(offered.files()).extracting(ApplicationCard.FileLink::label)
                .containsExactly("Adapter OrderController");

            final View.Interface used = (View.Interface) view(new ViewQuery.Interface("order", PAYMENT_CLIENT));
            assertThat(used.target().id()).isEqualTo("billing");
            assertThat(used.operations().getFirst().useCase()).isEqualTo(ElementRef.useCase("billing", PAY));
            assertThat(used.files()).isEmpty();
            assertThatThrownBy(() -> view(new ViewQuery.Interface("order", "x"))).isInstanceOf(DddlensException.class);
        }

        @Test
        @DisplayName("searches across the applications")
        void shouldSearch() {
            final View.Search search = (View.Search) view(new ViewQuery.Search("PlaceOrder"));
            assertThat(search.groups()).extracting(View.SearchGroup::kind).containsSubsequence(
                ElementRef.Kind.USE_CASE, ElementRef.Kind.TYPE);
            assertThat(search.groups()).filteredOn(group -> group.kind() == ElementRef.Kind.TYPE).singleElement()
                .satisfies(group -> assertThat(group.hits()).extracting(View.SearchHit::role)
                    .contains("PRIMARY_PORT"));
        }
    }

    @Test
    @DisplayName("verbindet erreichte Operationen mit dem Endpunkt der angebotenen Schnittstelle, Präfix und Platzhalter egal")
    void shouldLinkReachedOperationsToEndpoints() {
        final WorkspaceSnapshot delivered = DeploymentSamples.snapshot();

        final DeploymentView.Reachability reachability = (DeploymentView.Reachability) service.assemble(delivered,
            WorkspaceIndex.of(delivered), new DeploymentQuery.Reachability("order"));

        assertThat(reachability.rows()).singleElement().satisfies(row -> assertThat(row.endpoints())
            .containsExactly(new ElementRef(ElementRef.Kind.OPERATION, "order", "endpoint:" + ORDERS_API
                + " GET /orders/{id}", "GET /api/orders/{orderId}")));
    }

    @Test
    @DisplayName("findet die Zeile des Members, der eine Eigenschaft liest, sonst die der Deklaration")
    void shouldFindTheLineOfTheReader() {
        final String text = "package com.example;\n\n// timeout of the carrier\nclass CarrierClient {\n\n"
            + "    @ConfigProperty(name = \"carrier.timeout\", defaultValue = \"5s\")\n    String timeout;\n}\n";

        // the first line after the declaration that names the member: here its annotation
        assertThat(ViewAssemblyService.memberLine(text, "com.example.CarrierClient", "timeout")).isEqualTo(6);
        assertThat(ViewAssemblyService.memberLine(text, "com.example.CarrierClient", "url")).isEqualTo(4);
    }

    @Test
    @DisplayName("lässt die Eigenschaften ohne bekannte Quellen der Anwendung ohne Links in die Quellen")
    void shouldLeaveThePropertiesWithoutSourcesUnlinked() {
        final WorkspaceSnapshot delivered = DeploymentSamples.snapshot();

        final DeploymentView.Properties properties = (DeploymentView.Properties) service.assemble(delivered,
            WorkspaceIndex.of(delivered), new DeploymentQuery.Properties("order"));

        assertThat(properties.rows()).singleElement().satisfies(row -> {
            assertThat(row.values()).extracting(DeploymentView.PropertyCell::configuration).containsOnlyNulls();
            assertThat(row.readerSources()).isEmpty();
        });
    }

    @Test
    @DisplayName("tells which readers of a property have a view, so that a class outside the model is not linked")
    void shouldTellWhichReadersAreInTheModel() {
        final WorkspaceSnapshot delivered = DeploymentSamples.snapshot(List.of(ViewSamples.SERVICE + "#timeout",
            "com.example.order.ignored.CarrierSettings#host"));

        final DeploymentView.Properties properties = (DeploymentView.Properties) service.assemble(delivered,
            WorkspaceIndex.of(delivered), new DeploymentQuery.Properties("order"));

        assertThat(properties.rows()).singleElement().satisfies(row -> {
            assertThat(row.readers()).extracting(ElementRef::label).containsExactly("PlaceOrderService.timeout",
                "CarrierSettings.host");
            assertThat(row.readersInModel()).containsExactly(true, false);
        });
    }

    @Test
    @DisplayName("links the place of a value in a configuration file to its line on the Git host, else names it as text")
    void shouldLinkThePlaceOfAValueToTheGitHost() {
        final DeploymentView.SourceLink hosted = ViewAssemblyService.placeLink(
            "orders/src/main/resources/application.yaml:13", "https://github.com/example/shop", "abc123");
        assertThat(hosted.path()).isEqualTo("orders/src/main/resources/application.yaml");
        assertThat(hosted.line()).isEqualTo(13);
        assertThat(hosted.web()).isEqualTo(
            "https://github.com/example/shop/blob/abc123/orders/src/main/resources/application.yaml#L13");

        // without a known host the path in the repository and the line stay, without a link
        final DeploymentView.SourceLink local = ViewAssemblyService.placeLink(
            "orders/src/main/resources/application.yaml:13", null, null);
        assertThat(local.path()).isEqualTo("orders/src/main/resources/application.yaml");
        assertThat(local.line()).isEqualTo(13);
        assertThat(local.web()).isNull();
        // a file known only by its name has no place in the repository
        assertThat(ViewAssemblyService.placeLink("application.yaml:2", "https://github.com/example/shop", "abc123"))
            .isNull();
    }

    @Test
    @DisplayName("findet die Endpunkte der angebotenen Schnittstellen mit ihrer Methode")
    void shouldFindEndpoints() {
        final View.Search search = (View.Search) view(new ViewQuery.Search("/orders/{id}", false));

        assertThat(search.groups()).filteredOn(group -> group.kind() == ElementRef.Kind.OPERATION).singleElement()
            .satisfies(group -> assertThat(group.hits()).singleElement().satisfies(hit -> {
                assertThat(hit.ref()).isEqualTo(ElementRef.endpoint("order", ORDERS_API, "GET", "/orders/{id}"));
                assertThat(hit.role()).isEqualTo("GET");
            }));
    }
}
