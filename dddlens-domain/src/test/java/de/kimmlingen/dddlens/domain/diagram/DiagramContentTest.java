package de.kimmlingen.dddlens.domain.diagram;

import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.CallSite;
import de.kimmlingen.dddlens.domain.model.Cardinality;
import de.kimmlingen.dddlens.domain.model.ClassLinks;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.RelationDerivation;
import de.kimmlingen.dddlens.domain.model.Scope;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.List;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DiagramContentTest {

    private static final String BASE = "com.example.shop.";
    private static final TypeRef VOID = TypeRef.of("void");

    private static final TypeRef ORDER = type("domain.Order");
    private static final TypeRef ORDER_ID = type("domain.OrderId");
    private static final TypeRef LINE = type("domain.OrderLine");
    private static final TypeRef MONEY = type("domain.Money");
    private static final TypeRef ADDRESS = type("domain.Address");
    private static final TypeRef HOME = type("domain.HomeAddress");
    private static final TypeRef LOOSE = type("domain.Loose");
    private static final TypeRef INVOICE = type("domain.Invoice");
    private static final TypeRef INVOICE_ID = type("domain.InvoiceId");
    private static final TypeRef ORDERS = type("application.OrderRepository");
    private static final TypeRef INVOICES = type("application.InvoiceRepository");
    private static final TypeRef PLACE = type("application.PlaceOrderUseCase");
    private static final TypeRef HANDLER = type("application.PlaceOrderHandler");
    private static final TypeRef COMMAND = type("application.PlaceOrderCommand");
    private static final TypeRef INVOICING = type("application.InvoiceService");
    private static final TypeRef INVOICE_COMMAND = type("application.CreateInvoiceCommand");
    private static final TypeRef SUMMARY = type("application.OrderSummary");
    private static final TypeRef QUERY_PORT = type("application.OrderQueryPort");
    private static final TypeRef SUMMARIES = type("application.SummaryHandler");
    private static final TypeRef SUMMARY_QUERY = type("application.SummaryQuery");
    private static final TypeRef COUNTER = type("application.CountHandler");
    private static final TypeRef SYNC = type("application.SyncService");
    private static final TypeRef STEP = type("application.SyncService$Step");
    private static final TypeRef PING = type("application.PingService");
    private static final TypeRef PONG = type("application.PongService");
    private static final TypeRef IGNORED = type("application.IgnoredService");

    private static final TypeRef RESULT = type("model.ImportResult");
    private static final TypeRef STATUS = type("model.ImportStatus");
    private static final TypeRef BUNDLE = type("model.ImportBundle");
    private static final TypeRef ORPHAN = type("model.Orphan");
    private static final TypeRef KIND = type("model.Kind");
    private static final TypeRef IMPORT = type("port.ImportUseCase");
    private static final TypeRef IMPORT_HANDLER = type("usecase.ImportHandler");
    private static final TypeRef IMPORT_COMMAND = type("model.ImportCommand");
    private static final TypeRef STRATEGY = type("service.ImportStrategy");
    private static final TypeRef READER = type("port.BundleReader");
    private static final TypeRef CHECKER = type("service.OrphanChecker");

    private static final RoleSource SOURCE =RoleSource.of(RoleSourceKind.YAML_CLASS, "classes");

    private final DiagramContent content = new DiagramContent();

    @Test
    void shouldShowServicesAndAggregatesWithTheirFramesInTheOverview() {
        final DiagramScope scope = content.forOverview(model());

        assertThat(scope.focus()).isEmpty();
        assertThat(scope.included()).contains(ORDER, LINE, MONEY, ADDRESS, HOME, INVOICE, ORDERS, PLACE, HANDLER,
            COMMAND, SUMMARY, QUERY_PORT, SYNC, STEP, PING, PONG)
            .doesNotContain(LOOSE, ORDER_ID, INVOICE_ID, IGNORED);
        assertThat(scope.referenced()).containsExactly(ORDER);
    }

    @Test
    void shouldShowWhatFlowsIntoAnAggregate() {
        final DiagramScope scope = content.forAggregate(model(), ORDER, List.of(), List.of());

        assertThat(scope.focus()).containsExactly(ORDER);
        assertThat(scope.included()).containsExactlyInAnyOrder(ORDER, LINE, MONEY, ADDRESS, HOME, ORDERS, PLACE,
            HANDLER, COMMAND, SYNC, STEP, PING, PONG);
        assertThat(scope.referenced()).isEmpty();
    }

    @Test
    void shouldNameOtherAggregatesOnlyAsReference() {
        final DiagramScope scope = content.forAggregate(model(), INVOICE, List.of(), List.of());

        assertThat(scope.included()).containsExactlyInAnyOrder(INVOICE, INVOICES, INVOICING, INVOICE_COMMAND);
        assertThat(scope.referenced()).containsExactly(ORDER);
    }

    @Test
    void shouldShowTheOutgoingCallsOfTheFlowSources() {
        final DiagramScope scope = content.forAggregate(model(), INVOICE, List.of(), List.of(SYNC));

        assertThat(scope.included()).contains(SYNC, ORDERS, STEP).doesNotContain(ORDER, HANDLER);
    }

    @Test
    void shouldFollowTheMethodsThatReachAReadModelOfTheTopic() {
        final DiagramScope scope = content.forTopic(model(), List.of(SUMMARY), List.of());

        assertThat(scope.included()).containsExactlyInAnyOrder(SUMMARY, QUERY_PORT, SUMMARIES, SUMMARY_QUERY);
        assertThat(scope.included()).doesNotContain(COUNTER);
    }

    @Test
    void shouldShowAPartWithTheFlowsIntoItsTypes() {
        final DiagramScope scope = content.forPart(model(), List.of(INVOICE, INVOICING));

        assertThat(scope.focus()).containsExactly(INVOICING, INVOICE);
        assertThat(scope.included()).containsExactlyInAnyOrder(INVOICE, INVOICES, INVOICING, INVOICE_COMMAND);
    }

    @Test
    void shouldIgnoreFocusTypesThatAreNotShown() {
        final DiagramScope scope = content.forFocus(model(), List.of(IGNORED, ORDER_ID, TypeRef.of("org.other.Unknown")),
            List.of(IGNORED));

        assertThat(scope.focus()).isEmpty();
        assertThat(scope.included()).isEmpty();
        assertThat(scope.shows(ORDER)).isFalse();
    }

    @Test
    void shouldLeaveOutPackagesIgnoredByPatternsWithDotsInTheMiddle() {
        final ArchitectureModel model = model();
        final ArchitectureModel scoped = new ArchitectureModel(model.types(), model.roles(), model.relations(), null,
            new Scope(model.scope().packages(), List.of(PackagePattern.relativeTo("", "com.example..ping..")),
                Set.of()));
        final ArchitectureModel pinged = withPackage(scoped, "com.example.shop.application.ping.");

        assertThat(content.forAggregate(pinged, ORDER, List.of(), List.of()).included())
            .noneMatch(type -> type.qualifiedName().contains(".ping."));
        assertThat(content.forAggregate(scoped, ORDER, List.of(), List.of()).included()).contains(PING, PONG);
    }

    @Test
    void shouldFrameTheDomainTypesLikeTheDomainPicture() {
        final var frames = content.pictureFrames(model());

        assertThat(frames).containsKeys(LINE, HOME).doesNotContainKey(ORDER);
        assertThat(frames.get(LINE)).containsExactly(LINE, MONEY);
        final DiagramScope frame = content.forArea(model(), LINE);
        assertThat(frame.focus()).containsExactlyInAnyOrder(LINE, MONEY);
        assertThat(frame.included()).contains(LINE, MONEY);
        assertThat(content.forArea(model(), ORDER).included()).isEmpty();
    }

    @Test
    void shouldShowTheWayFromTheCommandThroughTheUseCaseToTheArea() {
        final ArchitectureModel model = modelWithoutAggregates();

        final DiagramScope result = content.forArea(model, RESULT);
        assertThat(result.focus()).containsExactly(RESULT, STATUS);
        assertThat(result.included()).containsExactlyInAnyOrder(RESULT, STATUS, IMPORT, IMPORT_HANDLER,
            IMPORT_COMMAND);
        assertThat(content.hasUseCase(model, result)).isTrue();

        final DiagramScope bundle = content.forArea(model, BUNDLE);
        assertThat(bundle.included()).containsExactlyInAnyOrder(BUNDLE, STRATEGY, READER, IMPORT_HANDLER, IMPORT,
            IMPORT_COMMAND);
        assertThat(content.hasUseCase(model, bundle)).isTrue();
    }

    @Test
    void shouldFindNoUseCaseForLoneModelsAndEnums() {
        final ArchitectureModel model = modelWithoutAggregates();

        final DiagramScope orphan = content.forArea(model, ORPHAN);
        assertThat(orphan.included()).containsExactlyInAnyOrder(ORPHAN, CHECKER);
        assertThat(content.hasUseCase(model, orphan)).isFalse();
        final DiagramScope kind = content.forArea(model, KIND);
        assertThat(kind.included()).containsExactly(KIND);
        assertThat(content.hasUseCase(model, kind)).isFalse();
    }

    @Test
    void shouldGiveTheSameContentForTheSameModel() {
        assertThat(content.forAggregate(model(), ORDER, List.of(SUMMARY), List.of(SYNC)))
            .isEqualTo(content.forAggregate(model(), ORDER, List.of(SUMMARY), List.of(SYNC)));
    }

    @Test
    void shouldLeaveOutAdaptersThatCarryTheRoleOfTheirPort() {
        final ArchitectureModel base = model();
        final TypeRef adapter = TypeRef.of(BASE + "adapter.out.SummaryAdapter");
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>(base.types());
        types.put(adapter, service(adapter, TypeKind.CLASS, QUERY_PORT,
            new MethodInfo("summaries", List.of(), TypeRef.of("java.util.List"), List.of(),
                "java.util.List<" + SUMMARY + ">")));
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>(base.roles());
        roles.put(adapter, new ResolvedRoles(new ResolvedRole(new RoleAssignment(adapter, Role.OUTBOUND_SERVICE,
            RoleDetails.none(), SOURCE), null), new ResolvedRole(new RoleAssignment(adapter, Role.SECONDARY_ADAPTER,
            RoleDetails.none(), SOURCE), null)));
        final ArchitectureModel bare = new ArchitectureModel(types, roles, null, null, base.scope());
        final ArchitectureModel model = new ArchitectureModel(types, roles,
            new RelationDerivation().derive(bare, ClassLinks.none()), null, base.scope());

        assertThat(content.forOverview(model).included()).contains(QUERY_PORT, SUMMARY).doesNotContain(adapter);
        assertThat(content.forFocus(model, List.of(SUMMARY), List.of()).included()).doesNotContain(adapter);
    }

    private static ArchitectureModel model() {
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(ORDER, TypeInfo.of(ORDER, TypeKind.CLASS).withFields(List.of(field("id", ORDER_ID),
            new FieldInfo("lines", LINE, Cardinality.MANY), field("total", MONEY), field("address", ADDRESS))));
        types.put(ORDER_ID, TypeInfo.of(ORDER_ID, TypeKind.RECORD));
        types.put(LINE, TypeInfo.of(LINE, TypeKind.CLASS).withFields(List.of(field("price", MONEY))));
        types.put(MONEY, TypeInfo.of(MONEY, TypeKind.RECORD));
        types.put(ADDRESS, TypeInfo.of(ADDRESS, TypeKind.ABSTRACT_CLASS));
        types.put(HOME, TypeInfo.of(HOME, TypeKind.CLASS, ADDRESS));
        types.put(LOOSE, TypeInfo.of(LOOSE, TypeKind.RECORD));
        types.put(INVOICE, TypeInfo.of(INVOICE, TypeKind.CLASS).withFields(List.of(field("invoiceId", INVOICE_ID),
            field("order", ORDER_ID))));
        types.put(INVOICE_ID, TypeInfo.of(INVOICE_ID, TypeKind.RECORD));
        types.put(ORDERS, service(ORDERS, TypeKind.INTERFACE, null, method("save", List.of(ORDER), VOID)));
        types.put(INVOICES, service(INVOICES, TypeKind.INTERFACE, null, method("save", List.of(INVOICE), VOID)));
        types.put(PLACE, service(PLACE, TypeKind.INTERFACE, null, method("execute", List.of(COMMAND), ORDER_ID)));
        types.put(HANDLER, service(HANDLER, TypeKind.CLASS, PLACE,
            method("execute", List.of(COMMAND), ORDER_ID, call(HANDLER, "persist"), call(ORDER, "<init>")),
            method("persist", List.of(ORDER), VOID, call(ORDERS, "save"))));
        types.put(COMMAND, TypeInfo.of(COMMAND, TypeKind.RECORD));
        types.put(INVOICING, service(INVOICING, TypeKind.CLASS, null,
            method("create", List.of(INVOICE_COMMAND), VOID, call(INVOICES, "save"))));
        types.put(INVOICE_COMMAND, TypeInfo.of(INVOICE_COMMAND, TypeKind.RECORD));
        types.put(SUMMARY, TypeInfo.of(SUMMARY, TypeKind.RECORD));
        types.put(QUERY_PORT, service(QUERY_PORT, TypeKind.INTERFACE, null,
            new MethodInfo("summaries", List.of(), TypeRef.of("java.util.List"), List.of(),
                "java.util.List<" + SUMMARY + ">"),
            method("count", List.of(), TypeRef.of("long"))));
        types.put(SUMMARIES, service(SUMMARIES, TypeKind.CLASS, null,
            method("handle", List.of(SUMMARY_QUERY), VOID, call(QUERY_PORT, "summaries"))));
        types.put(SUMMARY_QUERY, TypeInfo.of(SUMMARY_QUERY, TypeKind.RECORD));
        types.put(COUNTER, service(COUNTER, TypeKind.CLASS, null,
            method("count", List.of(), TypeRef.of("long"), call(QUERY_PORT, "count"))));
        types.put(SYNC, service(SYNC, TypeKind.CLASS, null,
            method("sync", List.of(), VOID, call(ORDERS, "save"), call(STEP, "run"))));
        types.put(STEP, service(STEP, TypeKind.CLASS, null, method("run", List.of(), VOID)));
        types.put(PING, service(PING, TypeKind.CLASS, null, method("ping", List.of(), VOID, call(PONG, "pong"))));
        types.put(PONG, service(PONG, TypeKind.CLASS, null,
            method("pong", List.of(), VOID, call(PING, "ping"), call(ORDERS, "save"))));
        types.put(IGNORED, service(IGNORED, TypeKind.CLASS, null,
            method("run", List.of(), VOID, call(ORDERS, "save"))));

        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        roles.put(ORDER, ddd(ORDER, Role.AGGREGATE_ROOT, RoleDetails.none().withIdentityField("id")));
        roles.put(ORDER_ID, ddd(ORDER_ID, Role.IDENTITY, null));
        roles.put(LINE, ddd(LINE, Role.ENTITY, null));
        roles.put(MONEY, ddd(MONEY, Role.VALUE_OBJECT, null));
        roles.put(ADDRESS, ddd(ADDRESS, Role.VALUE_OBJECT, null));
        roles.put(HOME, ddd(HOME, Role.VALUE_OBJECT, null));
        roles.put(LOOSE, ddd(LOOSE, Role.VALUE_OBJECT, null));
        roles.put(INVOICE, ddd(INVOICE, Role.AGGREGATE_ROOT, RoleDetails.none().withIdentityField("invoiceId")));
        roles.put(INVOICE_ID, ddd(INVOICE_ID, Role.IDENTITY, null));
        roles.put(ORDERS, ddd(ORDERS, Role.REPOSITORY, RoleDetails.none().withAggregate(ORDER)));
        roles.put(INVOICES, ddd(INVOICES, Role.REPOSITORY, RoleDetails.none().withAggregate(INVOICE)));
        for (final TypeRef service : List.of(PLACE, HANDLER, INVOICING, SUMMARIES, COUNTER, SYNC, STEP, PING, PONG,
            IGNORED)) {
            roles.put(service, ddd(service, Role.APPLICATION_SERVICE, null));
        }
        roles.put(COMMAND, ddd(COMMAND, Role.DOMAIN_COMMAND, null));
        roles.put(INVOICE_COMMAND, ddd(INVOICE_COMMAND, Role.DOMAIN_COMMAND, null));
        roles.put(SUMMARY_QUERY, ddd(SUMMARY_QUERY, Role.DOMAIN_COMMAND, null));
        roles.put(SUMMARY, ddd(SUMMARY, Role.READ_MODEL, null));
        roles.put(QUERY_PORT, ddd(QUERY_PORT, Role.OUTBOUND_SERVICE, null));
        final Scope scope = new Scope(List.of(PackagePattern.relativeTo("", "com.example.shop..")), List.of(),
            Set.of(IGNORED));
        final ArchitectureModel model = new ArchitectureModel(types, roles, null, null, scope);
        return new ArchitectureModel(types, roles, new RelationDerivation().derive(model, ClassLinks.none()), null,
            scope);
    }

    /**
     * An application without aggregates: a use case processes a command and returns a result, its handler calls a
     * strategy working on a bundle a port reads; a checker works on a model no use case reaches; an enum stands
     * alone.
     */
    private static ArchitectureModel modelWithoutAggregates() {
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(RESULT, TypeInfo.of(RESULT, TypeKind.RECORD).withFields(List.of(field("status", STATUS))));
        types.put(STATUS, TypeInfo.of(STATUS, TypeKind.ENUM));
        types.put(BUNDLE, TypeInfo.of(BUNDLE, TypeKind.RECORD));
        types.put(ORPHAN, TypeInfo.of(ORPHAN, TypeKind.RECORD));
        types.put(KIND, TypeInfo.of(KIND, TypeKind.ENUM));
        types.put(IMPORT_COMMAND, TypeInfo.of(IMPORT_COMMAND, TypeKind.RECORD));
        types.put(IMPORT, service(IMPORT, TypeKind.INTERFACE, null,
            method("execute", List.of(IMPORT_COMMAND), RESULT)));
        types.put(IMPORT_HANDLER, service(IMPORT_HANDLER, TypeKind.CLASS, IMPORT,
            method("execute", List.of(IMPORT_COMMAND), RESULT, call(STRATEGY, "run")))
            .withFields(List.of(field("strategy", STRATEGY))));
        types.put(STRATEGY, service(STRATEGY, TypeKind.CLASS, null, method("run", List.of(BUNDLE), VOID)));
        types.put(READER, service(READER, TypeKind.INTERFACE, null, method("read", List.of(), BUNDLE)));
        types.put(CHECKER, service(CHECKER, TypeKind.CLASS, null, method("check", List.of(ORPHAN), VOID)));

        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        for (final TypeRef model : List.of(RESULT, BUNDLE, ORPHAN, KIND)) {
            roles.put(model, ddd(model, Role.APPLICATION_MODEL, null));
        }
        for (final TypeRef service : List.of(IMPORT, IMPORT_HANDLER, STRATEGY, CHECKER)) {
            roles.put(service, ddd(service, Role.APPLICATION_SERVICE, null));
        }
        roles.put(READER, ddd(READER, Role.OUTBOUND_SERVICE, null));
        roles.put(IMPORT_COMMAND, ddd(IMPORT_COMMAND, Role.DOMAIN_COMMAND, null));
        final Scope scope = new Scope(List.of(PackagePattern.relativeTo("", "com.example.shop..")), List.of(),
            Set.of());
        return new ArchitectureModel(types, roles, null, null, scope);
    }

    /** Moves the ping and pong services into another package, keeping their calls. */
    private static ArchitectureModel withPackage(final ArchitectureModel model, final String prefix) {
        final java.util.function.UnaryOperator<TypeRef> moved = type -> type.equals(PING) || type.equals(PONG)
            ? TypeRef.of(prefix + type.simpleName()) : type;
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        model.types().forEach((type, info) -> types.put(moved.apply(type), new TypeInfo(moved.apply(type),
            info.kind(), null, null, info.fields(), info.methods().stream().map(method -> new MethodInfo(method.name(),
                method.parameterTypes(), method.returnType(), method.calls().stream().map(call -> new CallSite(
                    moved.apply(call.owner()), call.method())).toList())).toList(), null, null)));
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        model.roles().forEach((type, role) -> roles.put(moved.apply(type), role));
        final ArchitectureModel bare = new ArchitectureModel(types, roles, null, null, model.scope());
        return new ArchitectureModel(types, roles, new RelationDerivation().derive(bare, ClassLinks.none()), null,
            model.scope());
    }

    private static TypeRef type(final String name) {
        return TypeRef.of(BASE + name);
    }

    private static FieldInfo field(final String name, final TypeRef type) {
        return new FieldInfo(name, type, Cardinality.ONE);
    }

    private static CallSite call(final TypeRef owner, final String method) {
        return new CallSite(owner, method);
    }

    private static MethodInfo method(final String name, final List<TypeRef> parameters, final TypeRef returned,
            final CallSite... calls) {
        return new MethodInfo(name, parameters, returned, List.of(calls));
    }

    private static TypeInfo service(final TypeRef type, final TypeKind kind, final TypeRef supertype,
            final MethodInfo... methods) {
        return new TypeInfo(type, kind, supertype == null ? null : new TreeSet<>(Set.of(supertype)), null, null,
            List.of(methods), null, null);
    }

    private static ResolvedRoles ddd(final TypeRef type, final Role role, final RoleDetails details) {
        return new ResolvedRoles(new ResolvedRole(new RoleAssignment(type, role,
            details == null ? RoleDetails.none() : details, SOURCE), null), null);
    }
}
