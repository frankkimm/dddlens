package de.kimmlingen.dddlens.domain.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.Serialization;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.usecase.HandoverDerivation.Handover;
import de.kimmlingen.dddlens.domain.usecase.HandoverDerivation.HandoverPath;
import de.kimmlingen.dddlens.domain.usecase.HandoverDerivation.Result;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("HandoverDerivation")
class HandoverDerivationTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");

    private final HandoverDerivation derivation = new HandoverDerivation();

    @Test
    @DisplayName("Erkennt Übergaben über Tabellen und verkettet sie bis zum fachlichen Auslöser")
    void shouldChainHandoversToTheTrigger() {
        final UseCaseView place = view("PlaceOrder", List.of(new AggregateAccess(ORDER, AccessKind.WRITE)),
            table("orders", AccessKind.WRITE, TableUse.INSERTS),
            table("pending_changes", AccessKind.WRITE, TableUse.INSERTS));
        final UseCaseView reconcile = view("Reconcile", List.of(),
            table("pending_changes", AccessKind.WRITE, TableUse.READS_ENTRIES, TableUse.CONSUMES),
            table("orders", AccessKind.READ, TableUse.READS_ENTRIES),
            table("outbox", AccessKind.WRITE, TableUse.INSERTS),
            table("status", AccessKind.WRITE, TableUse.INSERTS));
        final UseCaseView dispatch = view("Dispatch", List.of(),
            table("outbox", AccessKind.WRITE, TableUse.READS_ENTRIES, TableUse.CONSUMES),
            table("status", AccessKind.READ, TableUse.READS_ENTRIES),
            new Endpoint(EndpointKind.CHANNEL, "orders.events", "jms", null));
        final UseCaseView cleanup = view("Cleanup", List.of(),
            table("outbox", AccessKind.WRITE, TableUse.CONSUMES),
            table("process_log", AccessKind.WRITE, TableUse.CONSUMES));

        final Result result = derivation.derive(List.of(dispatch, cleanup, reconcile, place),
            Map.of("orders", ORDER), Map.of());

        assertThat(result.handovers()).extracting(Handover::table, h -> h.writer().name(), h -> h.reader().name())
            .containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple("outbox", "Reconcile", "Dispatch"),
                org.assertj.core.groups.Tuple.tuple("pending_changes", "PlaceOrder", "Reconcile"));
        assertThat(result.paths()).singleElement().satisfies(path -> {
            assertThat(path.channel()).isEqualTo("orders.events");
            assertThat(path.sender().name()).isEqualTo("Dispatch");
            assertThat(path.tables()).containsExactly("outbox", "pending_changes");
            assertThat(path.triggers()).extracting(EntryPoint::name).containsExactly("PlaceOrder");
        });
        assertThat(result.findings()).isEmpty();
    }

    @Test
    @DisplayName("Die Tabelle eines Aggregats, das der Leser schreibt, ist keine Übergabe")
    void shouldIgnoreTablesOfAggregatesTheReaderWrites() {
        final UseCaseView place = view("PlaceOrder", List.of(new AggregateAccess(ORDER, AccessKind.WRITE)),
            table("orders", AccessKind.WRITE, TableUse.INSERTS));
        final UseCaseView rename = view("RenameOrder", List.of(new AggregateAccess(ORDER, AccessKind.WRITE)),
            table("orders", AccessKind.WRITE, TableUse.READS_ENTRIES, TableUse.CONSUMES),
            new Endpoint(EndpointKind.CHANNEL, "orders.renamed", null, null));

        assertThat(derivation.derive(List.of(place, rename), Map.of("orders", ORDER), Map.of()).handovers())
            .isEmpty();
        assertThat(derivation.derive(List.of(place, rename), Map.of("orders", ORDER), Map.of("orders", true))
            .paths()).singleElement().satisfies(path -> assertThat(path.triggers()).extracting(EntryPoint::name)
                .containsExactly("PlaceOrder"));
    }

    @Test
    @DisplayName("Die Konfiguration schaltet die Erkennung je Tabelle ein oder aus")
    void shouldFollowTheConfigurationPerTable() {
        final UseCaseView plan = view("PlanJob", List.of(), table("jobs", AccessKind.WRITE));
        final UseCaseView run = view("RunJobs", List.of(),
            table("jobs", AccessKind.READ, TableUse.READS_ENTRIES),
            new Endpoint(EndpointKind.CHANNEL, "jobs.done", null, null));
        final UseCaseView queue = view("Enqueue", List.of(), table("queue", AccessKind.WRITE, TableUse.INSERTS));
        final UseCaseView work = view("Work", List.of(),
            table("queue", AccessKind.WRITE, TableUse.READS_ENTRIES, TableUse.CONSUMES),
            new Endpoint(EndpointKind.CHANNEL, "work.done", null, null));

        assertThat(derivation.derive(List.of(plan, run, queue, work), Map.of(), Map.of()).handovers())
            .extracting(Handover::table).containsExactly("queue");
        assertThat(derivation.derive(List.of(plan, run, queue, work), Map.of(),
            Map.of("jobs", true, "queue", false)).handovers()).extracting(Handover::table).containsExactly("jobs");
    }

    @Test
    @DisplayName("Meldet einen Weg, der zu einem Anwendungsfall zurückkehrt, und beendet ihn dort")
    void shouldReportCycles() {
        final UseCaseView first = view("First", List.of(),
            table("a", AccessKind.WRITE, TableUse.INSERTS),
            table("b", AccessKind.WRITE, TableUse.READS_ENTRIES, TableUse.CONSUMES),
            new Endpoint(EndpointKind.CHANNEL, "loop", null, null));
        final UseCaseView second = view("Second", List.of(),
            table("a", AccessKind.WRITE, TableUse.READS_ENTRIES, TableUse.CONSUMES),
            table("b", AccessKind.WRITE, TableUse.INSERTS));

        final Result result = derivation.derive(List.of(first, second), Map.of(), Map.of());

        assertThat(result.paths()).singleElement().satisfies(path -> {
            assertThat(path.handovers()).extracting(Handover::table).containsExactly("b");
            assertThat(path.triggers()).isEmpty();
        });
        assertThat(result.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.category()).isEqualTo(FindingCategory.HANDOVER_CYCLE);
            assertThat(finding.arguments()).containsExactly("loop", "First → Second → First");
        });
    }

    @Test
    @DisplayName("Liest aus den Methodennamen, was ein Anwendungsfall mit den Einträgen tut")
    void shouldTellTheUsesFromMethodNames() {
        assertThat(TableUse.of("append")).containsExactly(TableUse.INSERTS);
        assertThat(TableUse.of("findDue")).containsExactly(TableUse.READS_ENTRIES);
        assertThat(TableUse.of("markSent")).containsExactly(TableUse.CONSUMES);
        assertThat(TableUse.of("deleteByIds")).containsExactly(TableUse.CONSUMES);
        assertThat(TableUse.of("pollNext")).containsExactly(TableUse.READS_ENTRIES, TableUse.CONSUMES);
        assertThat(TableUse.of("settle")).isEmpty();
        assertThat(TableUse.of("address")).isEmpty();
    }

    @Test
    @DisplayName("Führt die vor dem Schreiben der Übergabe serialisierten Typen als Nachrichten des Kanals")
    void shouldCarryTheSerializedTypesToTheChannel() {
        final TypeRef serializer = TypeRef.of("com.example.adapter.out.EventSerializerAdapter");
        final TypeRef sender = TypeRef.of("com.example.adapter.out.EventSender");
        final TypeRef changed = TypeRef.of("com.example.api.OrderChangedDto");
        final UseCaseView reconcile = new UseCaseView(new EntryPoint(EntryKind.USE_CASE,
            TypeRef.of("com.example.application.Reconcile"), null, null), null, AccessKind.WRITE,
            List.of(new Participant(serializer, ViewLayer.OUTBOUND_ADAPTER, null, Reach.DIRECT)), null, List.of(),
            List.of(table("outbox", AccessKind.WRITE, TableUse.INSERTS)), null, null,
            List.of(new CallStep("com.example.application.Reconcile", "execute", "com.example.application.Port",
                "serialize", 0)));
        final UseCaseView dispatch = view("Dispatch", List.of(),
            table("outbox", AccessKind.WRITE, TableUse.READS_ENTRIES, TableUse.CONSUMES),
            new Endpoint(EndpointKind.CHANNEL, "orders.events", "jms", null));
        final AdapterModel adapters = new AdapterModel(null, null, null, null, null, null, null, null,
            List.of(new MessageChannel("orders.events", new MessageChannel.Technology("jms"),
                MessageChannel.Flow.OUT, sender, "send")), null, null, null,
            List.of(new Serialization(serializer, "serialize", List.of(changed)),
                new Serialization(serializer, "unused", List.of(TypeRef.of("com.example.api.Other")))));
        final ArchitectureModel model = new ArchitectureModel(new TreeMap<>(), new TreeMap<>(), null, null, null,
            adapters);

        final Result result = derivation.derive(List.of(reconcile, dispatch), Map.of(), Map.of(), true,
            view -> HandoverDerivation.serializedIn(view, adapters));

        assertThat(result.paths()).singleElement()
            .satisfies(path -> assertThat(path.messageTypes()).containsExactly(changed));
        assertThat(HandoverDerivation.withMessageTypes(model, result.paths()).adapters().sent())
            .singleElement().satisfies(channel -> assertThat(channel.messageTypes()).containsExactly(changed));
    }

    private static UseCaseView view(final String name, final List<AggregateAccess> aggregates,
            final Endpoint... endpoints) {
        return new UseCaseView(new EntryPoint(EntryKind.USE_CASE, TypeRef.of("com.example.application." + name),
            null, null), null, AccessKind.WRITE, null, null, aggregates, List.of(endpoints), null, null);
    }

    private static Endpoint table(final String name, final AccessKind access, final TableUse... uses) {
        return new Endpoint(EndpointKind.TABLE, name, null, access, false, null, Set.of(uses));
    }
}
