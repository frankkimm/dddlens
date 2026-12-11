package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ChannelRelation;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("CrossApplicationViewService")
class CrossApplicationViewServiceTest {

    private static final TypeRef IMPORT = TypeRef.of("com.example.imports.ImportUseCase");
    private static final TypeRef CLIENT = TypeRef.of("com.example.imports.CoreClient");
    private static final TypeRef CONTROLLER = TypeRef.of("com.example.core.UnitsController");
    private static final TypeRef CREATE = TypeRef.of("com.example.core.CreateUnitUseCase");
    private static final TypeRef DELETE = TypeRef.of("com.example.core.DeleteUnitUseCase");
    private static final TypeRef LISTENER = TypeRef.of("com.example.audit.UnitsListener");
    private static final TypeRef UNIT = TypeRef.of("com.example.core.Unit");

    private final CrossApplicationViewService service = new CrossApplicationViewService();

    @Test
    @DisplayName("continues a call through REST with the use case behind the called operation, compactly")
    void shouldContinueWithTheCalledUseCase() {
        final UseCaseView view = extend(derived("createUnit"), List.of(), 3).get("import").getFirst();

        assertThat(view.continuations()).hasSize(1);
        final Continuation continuation = view.continuations().getFirst();
        assertThat(continuation.application()).isEqualTo("core");
        assertThat(continuation.via()).isEqualTo("CoreClient");
        assertThat(continuation.certainty()).isEqualTo(Certainty.CERTAIN);
        assertThat(continuation.views()).extracting(continued -> continued.entry().type()).containsExactly(CREATE);
        final UseCaseView compact = continuation.views().getFirst();
        assertThat(compact.participants()).isEmpty();
        assertThat(compact.aggregates()).containsExactly(new AggregateAccess(UNIT, AccessKind.WRITE));
        assertThat(compact.endpoints()).extracting(Endpoint::name).containsExactly("units", "units.created");
    }

    @Test
    @DisplayName("finds the use cases through the called operations when the relation names an interface the "
        + "callers implement")
    void shouldContinueThroughTheOperationsOfAnImplementedInterface() {
        final InterfaceRelation throughApi = new InterfaceRelation(new InterfaceRelation.End("import", CLIENT),
            new InterfaceRelation.End("core", TypeRef.of("com.example.core.api.UnitsApi")),
            new InterfaceRelation.Derived(List.of(new InterfaceRelation.OperationMatch("POST", "/units", "create",
                "createUnit"))));

        final Continuation continuation = extend(throughApi, List.of(), 3).get("import").getFirst().continuations()
            .getFirst();

        assertThat(continuation.certainty()).isEqualTo(Certainty.CERTAIN);
        assertThat(continuation.views()).extracting(continued -> continued.entry().type()).containsExactly(CREATE);
    }

    @Test
    @DisplayName("marks all use cases of the offering adapter as possible when the operations are not known")
    void shouldMarkPossibleUseCasesWithoutOperations() {
        final Continuation continuation = extend(declared(), List.of(), 3).get("import").getFirst()
            .continuations().getFirst();

        assertThat(continuation.certainty()).isEqualTo(Certainty.POSSIBLE);
        assertThat(continuation.views()).extracting(continued -> continued.entry().type())
            .containsExactly(CREATE, DELETE);
    }

    @Test
    @DisplayName("continues through a named channel asynchronously, as deep as set, and not at depth 0")
    void shouldContinueThroughChannelsAndRespectTheDepth() {
        final List<ChannelRelation> channels = List.of(new ChannelRelation("core", "audit", "units.created",
            new Technology("JMS")));

        final Continuation rest = extend(derived("createUnit"), channels, 3).get("import").getFirst()
            .continuations().getFirst();
        assertThat(rest.views().getFirst().continuations()).extracting(Continuation::application,
            Continuation::certainty).containsExactly(org.assertj.core.groups.Tuple.tuple("audit", Certainty.ASYNC));
        assertThat(extend(derived("createUnit"), channels, 1).get("import").getFirst().continuations().getFirst()
            .views().getFirst().continuations()).isEmpty();
        assertThat(extend(derived("createUnit"), channels, 0).get("import").getFirst().continuations()).isEmpty();
        assertThat(extend(derived("createUnit"), channels, 3).get("core")).filteredOn(view -> view.entry().type()
            .equals(CREATE)).first().extracting(view -> view.continuations().getFirst().application())
            .isEqualTo("audit");
    }

    @Test
    @DisplayName("ends at applications without views and at a cycle")
    void shouldEndAtUnknownApplicationsAndCycles() {
        final SystemModel toNowhere = new SystemModel(null, List.of(new InterfaceRelation(
            new InterfaceRelation.End("import", CLIENT), new InterfaceRelation.End("billing", null),
            new InterfaceRelation.Derived(List.of()))), null, null, null, null);
        assertThat(service.extend(views(), toNowhere, 3).get("import").getFirst().continuations()).isEmpty();

        final SystemModel cycle = new SystemModel(null, List.of(), null, null, null, List.of(
            new ChannelRelation("core", "audit", "units.created", new Technology("JMS")),
            new ChannelRelation("audit", "core", "audit.done", new Technology("JMS"))));
        final Map<String, List<UseCaseView>> pair = new LinkedHashMap<>();
        pair.put("core", List.of(create(), receiver(CREATE_RECEIVER, "audit.done", "units.created")));
        pair.put("audit", List.of(receiver(LISTENER, "units.created", "audit.done")));
        final UseCaseView start = service.extend(pair, cycle, 9).get("core").getFirst();
        final UseCaseView audit = start.continuations().getFirst().views().getFirst();
        final UseCaseView back = audit.continuations().getFirst().views().getFirst();
        assertThat(back.entry().type()).isEqualTo(CREATE_RECEIVER);
        final UseCaseView again = back.continuations().getFirst().views().getFirst();
        assertThat(again.entry().type()).isEqualTo(LISTENER);
        assertThat(again.continuations()).as("the cycle ends at a use case already on the way").isEmpty();
    }

    @Test
    @DisplayName("names the contract channel at a channel and continues over it to a receiver of another name")
    void shouldNameAndFollowContractChannels() {
        final de.kimmlingen.dddlens.domain.api.ApiSpecification events =
            new de.kimmlingen.dddlens.domain.api.ApiSpecification("Unit events", "events.yaml", null, List.of(
                new de.kimmlingen.dddlens.domain.api.ContractChannel("unitEvents", null, "Units changed", null,
                    null)), null, null);
        final de.kimmlingen.dddlens.domain.system.SystemContracts contracts =
            new de.kimmlingen.dddlens.domain.system.SystemContracts(Map.of("core", List.of(events)), List.of(
                new de.kimmlingen.dddlens.domain.system.ChannelAssignment("core", "units.created", "Unit events",
                    "unitEvents", de.kimmlingen.dddlens.domain.system.ChannelAssignment.Basis.ADDRESS),
                new de.kimmlingen.dddlens.domain.system.ChannelAssignment("audit", "audit.units", "Unit events",
                    "unitEvents", de.kimmlingen.dddlens.domain.system.ChannelAssignment.Basis.WORKSPACE)), null);
        final SystemModel system = new SystemModel(null, List.of(), null, null, null, List.of(
            new ChannelRelation("core", "audit", "unitEvents", new Technology("JMS"), "Unit events#unitEvents", null,
                ChannelRelation.Basis.CONTRACT)), null, contracts);
        final Map<String, List<UseCaseView>> views = new LinkedHashMap<>();
        views.put("core", List.of(create()));
        views.put("audit", List.of(receiver(LISTENER, "audit.units", null)));

        final UseCaseView named = service.withContractChannels(service.extend(views, system, 3), system)
            .get("core").getFirst();

        assertThat(named.endpoints()).filteredOn(endpoint -> endpoint.kind() == EndpointKind.CHANNEL)
            .extracting(Endpoint::contractChannel).containsExactly("Units changed");
        assertThat(named.endpoints()).filteredOn(endpoint -> endpoint.kind() == EndpointKind.TABLE)
            .extracting(Endpoint::contractChannel).containsOnlyNulls();
        assertThat(named.continuations()).singleElement().satisfies(continuation -> assertThat(
            continuation.views()).extracting(view -> view.entry().type()).containsExactly(LISTENER));
    }

    private static final TypeRef CREATE_RECEIVER = TypeRef.of("com.example.core.UnitsCreatedListener");

    private Map<String, List<UseCaseView>> extend(final InterfaceRelation relation,
            final List<ChannelRelation> channels, final int depth) {
        return service.extend(views(), new SystemModel(null, List.of(relation), null, null, null, channels), depth);
    }

    private static InterfaceRelation derived(final String operation) {
        return new InterfaceRelation(new InterfaceRelation.End("import", CLIENT),
            new InterfaceRelation.End("core", CONTROLLER), new InterfaceRelation.Derived(List.of(
                new InterfaceRelation.OperationMatch("POST", "/units", "create", operation))));
    }

    private static InterfaceRelation declared() {
        return new InterfaceRelation(new InterfaceRelation.End("import", CLIENT),
            new InterfaceRelation.End("core", CONTROLLER), new InterfaceRelation.Derived(List.of()));
    }

    private static Map<String, List<UseCaseView>> views() {
        final Map<String, List<UseCaseView>> views = new LinkedHashMap<>();
        views.put("import", List.of(new UseCaseView(new EntryPoint(EntryKind.USE_CASE, IMPORT, null, null), null,
            AccessKind.WRITE, null, null, null, List.of(new Endpoint(EndpointKind.EXTERNAL_SYSTEM, "CoreClient",
                "core", null)), null, null)));
        views.put("core", List.of(create(), new UseCaseView(new EntryPoint(EntryKind.USE_CASE, DELETE, null,
            List.of("deleteUnit")), null, AccessKind.WRITE, List.of(caller()), null, null, null, null, null)));
        views.put("audit", List.of(receiver(LISTENER, "units.created", null)));
        return views;
    }

    private static UseCaseView create() {
        return new UseCaseView(new EntryPoint(EntryKind.USE_CASE, CREATE, null, List.of("createUnit")), null,
            AccessKind.WRITE, List.of(caller()), null, List.of(new AggregateAccess(UNIT, AccessKind.WRITE)),
            List.of(new Endpoint(EndpointKind.TABLE, "units", null, AccessKind.WRITE),
                new Endpoint(EndpointKind.CHANNEL, "units.created", "jms", null)), null, null);
    }

    private static UseCaseView receiver(final TypeRef type, final String channel, final String sends) {
        return new UseCaseView(new EntryPoint(EntryKind.MESSAGE_RECEIVER, type, channel, null), null,
            AccessKind.UNKNOWN, null, null, null, sends == null ? List.of()
                : List.of(new Endpoint(EndpointKind.CHANNEL, sends, null, null)), null, null);
    }

    private static Participant caller() {
        return new Participant(CONTROLLER, ViewLayer.INBOUND_ADAPTER, null, Reach.CALLER);
    }
}
