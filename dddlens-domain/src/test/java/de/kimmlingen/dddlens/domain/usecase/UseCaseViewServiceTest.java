package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.CallSite;
import de.kimmlingen.dddlens.domain.model.Layer;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.ModuleRef;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.PartRef;
import de.kimmlingen.dddlens.domain.model.Scope;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("UseCaseViewService")
class UseCaseViewServiceTest {

    private static final String BASE = "com.example.shop.";
    private static final TypeRef PLACE = type("application.PlaceOrderUseCase");
    private static final TypeRef PLACE_HANDLER = type("application.PlaceOrderHandler");
    private static final TypeRef PLACE_COMMAND = type("application.PlaceOrderCommand");
    private static final TypeRef FIND = type("application.FindOrderUseCase");
    private static final TypeRef FIND_HANDLER = type("application.FindOrderHandler");
    private static final TypeRef FIND_QUERY = type("application.FindOrderQuery");
    private static final TypeRef ORDER = type("domain.Order");
    private static final TypeRef LINE = type("domain.OrderLine");
    private static final TypeRef MONEY = type("domain.Money");
    private static final TypeRef ORDERS = type("application.OrderRepository");
    private static final TypeRef NOTIFIER = type("application.Notifier");
    private static final TypeRef STRATEGY = type("application.Discount");
    private static final TypeRef SEASONAL = type("application.SeasonalDiscount");
    private static final TypeRef LOYALTY = type("application.LoyaltyDiscount");
    private static final TypeRef HELPER = type("application.Helper");
    private static final TypeRef CONTROLLER = type("adapter.in.OrdersController");
    private static final TypeRef LISTENER = type("adapter.in.PaymentsListener");
    private static final TypeRef ADAPTER = type("adapter.out.OrderPersistenceAdapter");
    private static final TypeRef JPA = type("adapter.out.OrderJpaRepository");

    private static final RoleSource YAML = RoleSource.of(RoleSourceKind.YAML_CLASS, "classes");

    private final UseCaseViewService service = new UseCaseViewService();

    private static TypeRef type(final String name) {
        return TypeRef.of(BASE + name);
    }

    @Test
    @DisplayName("follows a writing use case from its caller through handler, domain and port to the table")
    void shouldFollowTheChainOfAWritingUseCase() {
        final UseCaseView view = view(PLACE, UseCaseViewSettings.defaults());

        assertThat(view.entry().kind()).isEqualTo(EntryKind.USE_CASE);
        assertThat(view.entry().operations()).containsExactly("placeOrder");
        assertThat(view.input()).isEqualTo(PLACE_COMMAND);
        assertThat(view.kind()).isEqualTo(AccessKind.WRITE);
        assertThat(view.participants()).extracting(Participant::layer, participant -> participant.type()
            .simpleName()).contains(tuple(ViewLayer.INBOUND_ADAPTER, "OrdersController"),
                tuple(ViewLayer.INBOUND_PORT, "PlaceOrderUseCase"), tuple(ViewLayer.APPLICATION, "PlaceOrderHandler"),
                tuple(ViewLayer.DOMAIN, "Order"), tuple(ViewLayer.DOMAIN, "OrderLine"),
                tuple(ViewLayer.OUTBOUND_PORT, "OrderRepository"),
                tuple(ViewLayer.OUTBOUND_ADAPTER, "OrderPersistenceAdapter"),
                tuple(ViewLayer.PERSISTENCE, "OrderJpaRepository"));
        assertThat(view.participants()).extracting(Participant::type).doesNotContain(FIND_HANDLER, MONEY);
        assertThat(view.participants().getFirst().reach()).isEqualTo(Reach.CALLER);
        assertThat(view.aggregates()).containsExactly(new AggregateAccess(ORDER, AccessKind.WRITE));
        assertThat(view.endpoints()).containsExactly(new Endpoint(EndpointKind.TABLE, "orders", null,
            AccessKind.WRITE, false, null, Set.of(TableUse.INSERTS)));
        assertThat(view.edges()).contains(new CallEdge(JPA.qualifiedName(), "TABLE:orders", false),
            new CallEdge(CONTROLLER.qualifiedName(), PLACE.qualifiedName(), false));
        assertThat(view.participants()).filteredOn(participant -> participant.type().equals(ORDER))
            .extracting(Participant::part).containsExactly(new PartRef("Ordering", "o"));
        assertThat(view.parts()).containsExactly("Ordering");
        assertThat(view.steps()).as("the calls that make the edges, with method and line where the class names it")
            .contains(new CallStep(PLACE_HANDLER.qualifiedName(), "execute", ORDERS.qualifiedName(), "save", 42),
                new CallStep(PLACE_HANDLER.qualifiedName(), "execute", ORDER.qualifiedName(), "<init>", 40),
                new CallStep(PLACE_HANDLER.qualifiedName(), "execute", NOTIFIER.qualifiedName(), "notify", 0));
        assertThat(view.steps()).extracting(CallStep::to).doesNotContain(MONEY.qualifiedName(),
            HELPER.qualifiedName());
    }

    @Test
    @DisplayName("returns the port steps a use case and a receiver reach, and none for an unknown entry")
    void shouldReturnTheReachedPortSteps() {
        final UseCaseViewService service = new UseCaseViewService();

        assertThat(service.reachedSteps(shop(), rims(), PLACE)).extracting(RimFacts.PortStep::port,
            RimFacts.PortStep::method).containsExactly(tuple(ORDERS, "save"));
        assertThat(service.reachedSteps(shop(), rims(), FIND)).extracting(RimFacts.PortStep::method)
            .containsExactly("find");
        assertThat(service.reachedSteps(shop(), rims(), LISTENER)).extracting(RimFacts.PortStep::method)
            .containsExactly("save");
        assertThat(service.reachedSteps(shop(), rims(), type("Unknown"))).isEmpty();
    }

    @Test
    @DisplayName("marks a use case taking a query as reading, with reading access and no caller")
    void shouldMarkAReadingUseCase() {
        final UseCaseView view = view(FIND, UseCaseViewSettings.defaults());

        assertThat(view.kind()).isEqualTo(AccessKind.READ);
        assertThat(view.input()).isEqualTo(FIND_QUERY);
        assertThat(view.aggregates()).containsExactly(new AggregateAccess(ORDER, AccessKind.READ));
        assertThat(view.endpoints()).extracting(Endpoint::access).containsExactly(AccessKind.READ);
        assertThat(view.openEnds()).containsExactly(new OpenEnd(FIND, OpenEndReason.NO_INBOUND_ADAPTER));
        assertThat(view.participants()).extracting(Participant::type).doesNotContain(PLACE_HANDLER, CONTROLLER);
    }

    @Test
    @DisplayName("reaches every implementation of an interface with several, marked as reached through it")
    void shouldReachAllImplementationsThroughAnInterface() {
        final UseCaseView view = view(PLACE, UseCaseViewSettings.defaults());

        assertThat(view.participants()).filteredOn(participant -> participant.reach() == Reach.VIA_INTERFACE)
            .extracting(Participant::type).containsExactly(LOYALTY, SEASONAL);
        assertThat(view.edges()).contains(new CallEdge(STRATEGY.qualifiedName(), SEASONAL.qualifiedName(), true));
    }

    @Test
    @DisplayName("names a port without adapter as open end, runs through a helper without role and leaves values out")
    void shouldNameOpenEnds() {
        final UseCaseView view = view(PLACE, UseCaseViewSettings.defaults());

        assertThat(view.openEnds()).containsExactly(new OpenEnd(NOTIFIER, OpenEndReason.PORT_WITHOUT_ADAPTER));
        assertThat(view.participants()).extracting(Participant::type).contains(NOTIFIER).doesNotContain(HELPER);
    }

    @Test
    @DisplayName("starts a view at a receiver of messages and follows what it calls")
    void shouldStartAtAReceiverOfMessages() {
        final UseCaseView view = views(UseCaseViewSettings.defaults()).stream()
            .filter(candidate -> candidate.entry().type().equals(LISTENER)).findFirst().orElseThrow();

        assertThat(view.entry().kind()).isEqualTo(EntryKind.MESSAGE_RECEIVER);
        assertThat(view.entry().channel()).isEqualTo("payments.completed");
        assertThat(view.kind()).isEqualTo(AccessKind.UNKNOWN);
        assertThat(view.participants()).extracting(Participant::type).contains(LISTENER, PLACE, PLACE_HANDLER,
            ORDERS);
    }

    @Test
    @DisplayName("selects use cases by switch, writing and names, use cases before receivers")
    void shouldSelectUseCases() {
        assertThat(views(UseCaseViewSettings.off())).isEmpty();
        assertThat(views(UseCaseViewSettings.defaults())).extracting(view -> view.entry().name())
            .containsExactly("FindOrderUseCase", "PlaceOrderUseCase", "PaymentsListener");
        assertThat(views(new UseCaseViewSettings(true, UseCaseSelection.WRITING, null, null, 15)))
            .extracting(view -> view.entry().name()).containsExactly("PlaceOrderUseCase", "PaymentsListener");
        assertThat(views(new UseCaseViewSettings(true, null, new TreeSet<>(Set.of(FIND)), null, 15)))
            .extracting(view -> view.entry().name()).containsExactly("FindOrderUseCase");
    }

    @Test
    @DisplayName("names a use case without implementation and starts at service classes without use case interfaces")
    void shouldHandleMissingImplementationAndServiceClasses() {
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(PLACE, new TypeInfo(PLACE, TypeKind.INTERFACE, null, null, null,
            List.of(method("execute", List.of(PLACE_COMMAND))), null, null, null));
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        roles.put(PLACE, ddd(PLACE, Role.APPLICATION_SERVICE, null));
        final UseCaseView missing = service.views(model(types, roles, new TreeMap<>()), RimFacts.empty(), null,
            UseCaseViewSettings.defaults()).getFirst();

        assertThat(missing.openEnds()).extracting(OpenEnd::reason)
            .containsExactly(OpenEndReason.NO_IMPLEMENTATION, OpenEndReason.NO_INBOUND_ADAPTER);

        final SortedMap<TypeRef, TypeInfo> layered = new TreeMap<>();
        layered.put(PLACE_HANDLER, new TypeInfo(PLACE_HANDLER, TypeKind.CLASS, null, null, null,
            List.of(method("place", List.of(), new CallSite(ORDERS, "save"))), null, null, null));
        layered.put(ORDERS, TypeInfo.of(ORDERS, TypeKind.INTERFACE));
        final SortedMap<TypeRef, ResolvedRoles> layeredRoles = new TreeMap<>();
        layeredRoles.put(PLACE_HANDLER, ddd(PLACE_HANDLER, Role.APPLICATION_SERVICE, null));
        layeredRoles.put(ORDERS, ddd(ORDERS, Role.REPOSITORY, aggregate(ORDER)));
        final UseCaseView service = this.service.views(model(layered, layeredRoles, new TreeMap<>()),
            RimFacts.empty(), List.of(type("application.Unknown")), UseCaseViewSettings.defaults()).getFirst();

        assertThat(service.entry().kind()).isEqualTo(EntryKind.SERVICE);
        assertThat(service.aggregates()).containsExactly(new AggregateAccess(ORDER, AccessKind.WRITE));
        assertThat(service.openEnds()).extracting(OpenEnd::reason)
            .containsExactly(OpenEndReason.PORT_WITHOUT_ADAPTER, OpenEndReason.NO_INBOUND_ADAPTER);
    }

    @Test
    @DisplayName("leaves out exceptions, also those extending an exception of a library outside the model")
    void shouldLeaveOutExceptions() {
        final TypeRef failure = type("application.ImportFailedException");
        final TypeRef base = type("application.ApplicationException");
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(PLACE_HANDLER, new TypeInfo(PLACE_HANDLER, TypeKind.CLASS, null, null, null,
            List.of(method("place", List.of(), new CallSite(failure, "<init>"), new CallSite(base, "<init>"))), null,
            null, null));
        types.put(failure, new TypeInfo(failure, TypeKind.CLASS, new TreeSet<>(Set.of(base)), null, null, List.of(),
            null, null, null));
        types.put(base, new TypeInfo(base, TypeKind.CLASS, new TreeSet<>(Set.of(TypeRef.of(
            "com.library.error.ServiceException"))), null, null, List.of(), null, null, null));
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        roles.put(PLACE_HANDLER, ddd(PLACE_HANDLER, Role.APPLICATION_SERVICE, null));

        final UseCaseView view = service.views(model(types, roles, new TreeMap<>()), RimFacts.empty(), null,
            UseCaseViewSettings.defaults()).getFirst();

        assertThat(view.participants()).extracting(Participant::type).doesNotContain(failure, base);
        assertThat(view.openEnds()).extracting(OpenEnd::reason).containsExactly(OpenEndReason.NO_INBOUND_ADAPTER);
    }

    @Test
    @DisplayName("tells writing methods from reading ones by their names")
    void shouldTellWritingMethods() {
        assertThat(UseCaseViewService.writing("saveAll")).isTrue();
        assertThat(UseCaseViewService.writing("persist")).isTrue();
        assertThat(UseCaseViewService.writing("findById")).isFalse();
        assertThat(UseCaseViewService.writing("syncAll")).isTrue();
        assertThat(UseCaseViewService.writing("executeBatch")).isTrue();
        assertThat(UseCaseViewService.writing("createQuery")).isFalse();
        assertThat(UseCaseViewService.writing("createOrder")).isTrue();
    }

    @Test
    @DisplayName("lets a query that is built or a connection that is reached take the access of the port method")
    void shouldTakeTheAccessOfThePortMethodForNeutralCalls() {
        assertThat(UseCaseViewService.access("createQuery", "findAll")).isEqualTo(AccessKind.READ);
        assertThat(UseCaseViewService.access("createNativeQuery", "findByName")).isEqualTo(AccessKind.READ);
        assertThat(UseCaseViewService.access("unwrap", "syncAll")).isEqualTo(AccessKind.WRITE);
        assertThat(UseCaseViewService.access("getConnection", "importOrders")).isEqualTo(AccessKind.WRITE);
        assertThat(UseCaseViewService.access("persist", "findOrCreate")).isEqualTo(AccessKind.WRITE);
        assertThat(UseCaseViewService.access("find", "deleteAll")).isEqualTo(AccessKind.READ);
    }

    @Test
    @DisplayName("runs through a helper, takes an interface without role as callback and finds an adapter through an "
        + "extension of its port")
    void shouldFollowHelpersCallbacksAndExtensions() {
        final TypeRef useCase = type("application.ExportUseCase");
        final TypeRef handler = type("application.ExportHandler");
        final TypeRef state = type("application.ExportHandler$Run");
        final TypeRef progress = type("application.Progress");
        final TypeRef port = type("application.port.out.PagePort");
        final TypeRef extension = type("spi.PageExtension");
        final TypeRef adapter = type("adapter.out.HtmlPageAdapter");
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(useCase, new TypeInfo(useCase, TypeKind.INTERFACE, null, null, null,
            List.of(method("execute", List.of())), null, null, null));
        types.put(handler, new TypeInfo(handler, TypeKind.CLASS, new TreeSet<>(Set.of(useCase)), null, null,
            List.of(method("execute", List.of(), new CallSite(state, "build"), new CallSite(progress, "step"))),
            null, null, null));
        types.put(state, new TypeInfo(state, TypeKind.CLASS, null, null, null,
            List.of(method("build", List.of(), new CallSite(port, "write"))), null, null, null));
        types.put(progress, TypeInfo.of(progress, TypeKind.INTERFACE));
        types.put(port, TypeInfo.of(port, TypeKind.INTERFACE));
        types.put(extension, new TypeInfo(extension, TypeKind.INTERFACE, new TreeSet<>(Set.of(port)), null, null,
            List.of(), null, null, null));
        types.put(adapter, new TypeInfo(adapter, TypeKind.CLASS, new TreeSet<>(Set.of(extension)), null, null,
            List.of(method("write", List.of())), null, null, null));
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        roles.put(useCase, ddd(useCase, Role.APPLICATION_SERVICE, null));
        roles.put(handler, ddd(handler, Role.APPLICATION_SERVICE, null));
        roles.put(port, new ResolvedRoles(null, new ResolvedRole(new RoleAssignment(port, Role.SECONDARY_PORT, null,
            YAML), List.of())));
        roles.put(adapter, new ResolvedRoles(null, new ResolvedRole(new RoleAssignment(adapter,
            Role.SECONDARY_ADAPTER, null, YAML), List.of())));

        final UseCaseView view = service.views(model(types, roles, new TreeMap<>()), new RimFacts(List.of(
            new RimFacts.Caller(CONTROLLER, useCase, List.of())), List.of(), List.of()), null,
            UseCaseViewSettings.defaults()).stream().filter(candidate -> candidate.entry().type().equals(useCase))
            .findFirst().orElseThrow();

        assertThat(view.openEnds()).isEmpty();
        assertThat(view.participants()).extracting(Participant::type).contains(port, adapter)
            .doesNotContain(state, progress);
    }

    private UseCaseView view(final TypeRef entry, final UseCaseViewSettings settings) {
        return views(settings).stream().filter(view -> view.entry().type().equals(entry)).findFirst()
            .orElseThrow();
    }

    private List<UseCaseView> views(final UseCaseViewSettings settings) {
        return service.views(shop(), rims(), null, settings);
    }

    private static RimFacts rims() {
        return new RimFacts(List.of(new RimFacts.Caller(CONTROLLER, PLACE, List.of("placeOrder"))),
            List.of(new RimFacts.PortStep(ORDERS, "save", ADAPTER, List.of(JPA),
                    List.of(new Endpoint(EndpointKind.TABLE, "orders", null, AccessKind.WRITE))),
                new RimFacts.PortStep(ORDERS, "find", ADAPTER, List.of(JPA),
                    List.of(new Endpoint(EndpointKind.TABLE, "orders", null, AccessKind.READ)))),
            List.of(new RimFacts.Receiver(LISTENER, "payments.completed", List.of(new CallSite(PLACE, "execute")))));
    }

    private static ArchitectureModel shop() {
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(PLACE, new TypeInfo(PLACE, TypeKind.INTERFACE, null, null, null,
            List.of(method("execute", List.of(PLACE_COMMAND))), null, null, null));
        final MethodInfo execute = method("execute", List.of(PLACE_COMMAND), new CallSite(ORDER, "<init>"),
            new CallSite(MONEY, "of"), new CallSite(STRATEGY, "apply"), new CallSite(ORDERS, "save"),
            new CallSite(NOTIFIER, "notify"), new CallSite(HELPER, "run"),
            new CallSite(TypeRef.of("java.util.List"), "of"));
        types.put(PLACE_HANDLER, new TypeInfo(PLACE_HANDLER, TypeKind.CLASS, new TreeSet<>(Set.of(PLACE)), null, null,
            List.of(new MethodInfo(execute.name(), execute.parameterTypes(), execute.returnType(), execute.calls(),
                execute.declaredReturnType(), execute.publicMethod(), Map.of(
                    new CallSite(ORDER, "<init>"), 40, new CallSite(ORDERS, "save"), 42))), null, null, null));
        types.put(PLACE_COMMAND, TypeInfo.of(PLACE_COMMAND, TypeKind.RECORD));
        types.put(FIND, new TypeInfo(FIND, TypeKind.INTERFACE, null, null, null,
            List.of(method("execute", List.of(FIND_QUERY))), null, null, null));
        types.put(FIND_HANDLER, new TypeInfo(FIND_HANDLER, TypeKind.CLASS, new TreeSet<>(Set.of(FIND)), null, null,
            List.of(method("execute", List.of(FIND_QUERY), new CallSite(ORDERS, "find"))), null, null, null));
        types.put(FIND_QUERY, TypeInfo.of(FIND_QUERY, TypeKind.RECORD));
        types.put(ORDER, new TypeInfo(ORDER, TypeKind.CLASS, null, null, null,
            List.of(method("<init>", List.of(), new CallSite(LINE, "<init>"))), null, null, null));
        types.put(LINE, TypeInfo.of(LINE, TypeKind.CLASS));
        types.put(MONEY, TypeInfo.of(MONEY, TypeKind.RECORD));
        types.put(ORDERS, TypeInfo.of(ORDERS, TypeKind.INTERFACE));
        types.put(NOTIFIER, TypeInfo.of(NOTIFIER, TypeKind.INTERFACE));
        types.put(STRATEGY, TypeInfo.of(STRATEGY, TypeKind.INTERFACE));
        types.put(SEASONAL, new TypeInfo(SEASONAL, TypeKind.CLASS, new TreeSet<>(Set.of(STRATEGY)), null, null,
            List.of(), null, null, null));
        types.put(LOYALTY, new TypeInfo(LOYALTY, TypeKind.CLASS, new TreeSet<>(Set.of(STRATEGY)), null, null,
            List.of(), null, null, null));
        types.put(HELPER, TypeInfo.of(HELPER, TypeKind.CLASS));
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        roles.put(PLACE, ddd(PLACE, Role.APPLICATION_SERVICE, null));
        roles.put(PLACE_HANDLER, ddd(PLACE_HANDLER, Role.APPLICATION_SERVICE, null));
        roles.put(PLACE_COMMAND, ddd(PLACE_COMMAND, Role.DOMAIN_COMMAND, null));
        roles.put(FIND, ddd(FIND, Role.APPLICATION_SERVICE, null));
        roles.put(FIND_HANDLER, ddd(FIND_HANDLER, Role.APPLICATION_SERVICE, null));
        roles.put(FIND_QUERY, ddd(FIND_QUERY, Role.DOMAIN_COMMAND,
            new RoleDetails(null, null, null, null, null, true, null, null, null, null)));
        roles.put(ORDER, ddd(ORDER, Role.AGGREGATE_ROOT, null));
        roles.put(LINE, ddd(LINE, Role.ENTITY, null));
        roles.put(MONEY, ddd(MONEY, Role.VALUE_OBJECT, null));
        roles.put(ORDERS, ddd(ORDERS, Role.REPOSITORY, aggregate(ORDER)));
        roles.put(NOTIFIER, new ResolvedRoles(new ResolvedRole(new RoleAssignment(NOTIFIER, Role.OUTBOUND_SERVICE,
            null, YAML), List.of()), new ResolvedRole(new RoleAssignment(NOTIFIER, Role.SECONDARY_PORT, null, YAML),
                List.of())));
        roles.put(STRATEGY, ddd(STRATEGY, Role.DOMAIN_SERVICE, null));
        roles.put(SEASONAL, ddd(SEASONAL, Role.DOMAIN_SERVICE, null));
        roles.put(LOYALTY, ddd(LOYALTY, Role.DOMAIN_SERVICE, null));
        final SortedMap<TypeRef, TypePlacement> placements = new TreeMap<>();
        placements.put(ORDER, new TypePlacement(new Layer("domain", "d"), new ModuleRef("shop", "s"),
            new PartRef("Ordering", "o")));
        return model(types, roles, placements);
    }

    private static ArchitectureModel model(final SortedMap<TypeRef, TypeInfo> types,
            final SortedMap<TypeRef, ResolvedRoles> roles, final SortedMap<TypeRef, TypePlacement> placements) {
        return new ArchitectureModel(types, roles, null, null, new Scope(List.of(PackagePattern.relativeTo(
            "com.example.shop", "com.example.shop..")), List.of(), Set.of())).withPlacements(placements);
    }

    private static MethodInfo method(final String name, final List<TypeRef> parameters, final CallSite... calls) {
        return new MethodInfo(name, parameters, TypeRef.of("void"), List.of(calls), null, true);
    }

    private static RoleDetails aggregate(final TypeRef aggregate) {
        return new RoleDetails(null, null, null, aggregate, null, false, null, null, null, null);
    }

    private static ResolvedRoles ddd(final TypeRef type, final Role role, final RoleDetails details) {
        return new ResolvedRoles(new ResolvedRole(new RoleAssignment(type, role, details, YAML), List.of()), null);
    }
}
