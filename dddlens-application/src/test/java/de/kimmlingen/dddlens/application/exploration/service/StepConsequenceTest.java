package de.kimmlingen.dddlens.application.exploration.service;

import de.kimmlingen.dddlens.domain.export.ExportedEdges;
import de.kimmlingen.dddlens.domain.export.ExportedRelation;
import de.kimmlingen.dddlens.domain.export.ExportedViews;
import de.kimmlingen.dddlens.domain.export.ExportedViews.Participant;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.process.ProcessCode.OpenPerformer;
import de.kimmlingen.dddlens.domain.process.WorkerProposal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Consequences of a step and proposals for open performers")
class StepConsequenceTest {

    private static final ExportedViews.Endpoint LEDGER = new ExportedViews.Endpoint("EXTERNAL_SYSTEM", "ledger",
        null, "WRITE", null);

    private static ExportedViews.UseCase useCase(final String entry, final List<Participant> participants) {
        return new ExportedViews.UseCase(entry, "USE_CASE", null, List.of(), null, "WRITE", participants, List.of(),
            List.of(LEDGER), List.of(), List.of());
    }

    @Test
    @DisplayName("follows a calling performer and an implementing one through ports to the endpoints")
    void shouldFollowThePerformerIntoTheUseCases() {
        final List<ExportedViews.UseCase> useCases = List.of(
            useCase("a.Book", List.of(new Participant("a.Worker", "INBOUND_ADAPTER", null, "CALLER"),
                new Participant("a.LedgerPort", "OUTBOUND_PORT", null, "DIRECT"),
                new Participant("a.LedgerClient", "OUTBOUND_ADAPTER", null, "DIRECT"))),
            useCase("a.Step", List.of(new Participant("a.BookStep", "APPLICATION", null, "DIRECT"))),
            useCase("a.Other", List.of()));

        final StepConsequence called = StepConsequence.of("a.Worker", useCases);
        final StepConsequence implemented = StepConsequence.of("a.BookStep", useCases);

        assertThat(called.useCases()).containsExactly("a.Book");
        assertThat(called.ports()).containsExactly("a.LedgerPort");
        assertThat(called.adapters()).containsExactly("a.LedgerClient");
        assertThat(called.endpoints()).containsExactly(LEDGER);
        assertThat(implemented.useCases()).containsExactly("a.Step");
        assertThat(StepConsequence.of("a.Other", useCases).useCases()).containsExactly("a.Other");
        assertThat(StepConsequence.of("a.None", null).useCases()).isEmpty();
    }

    @Test
    @DisplayName("takes the ports of a performer from its own relations when one use case has several implementations")
    void shouldTakeThePortsOfThePerformer() {
        final List<ExportedViews.UseCase> useCases = List.of(useCase("a.Task", List.of(
            new Participant("a.ConfirmStep", "APPLICATION", null, "DIRECT"),
            new Participant("a.CloseStep", "APPLICATION", null, "DIRECT"),
            new Participant("a.LedgerPort", "OUTBOUND_PORT", null, "DIRECT"),
            new Participant("a.LedgerClient", "OUTBOUND_ADAPTER", null, "DIRECT"))));
        final List<ExportedRelation> relations = List.of(
            new ExportedRelation("a.ConfirmStep", "a.Task", "IMPLEMENTS", null, null),
            new ExportedRelation("a.ConfirmStep", "a.Letters", "USES", null, null),
            new ExportedRelation("a.Letters", "a.AddressPort", "USES", null, null),
            new ExportedRelation("a.AddressPort", "a.Address", "PROVIDES", null, null),
            new ExportedRelation("a.CloseStep", "a.LedgerPort", "USES", null, null));
        final ExportedEdges edges = new ExportedEdges(null, List.of(
            new ExportedEdges.Outbound("a.AddressAdapter", List.of("a.AddressPort"), List.of(
                new ExportedEdges.Interface("a.rest.AddressClient", List.of())), List.of()),
            new ExportedEdges.Outbound("a.LedgerClient", List.of("a.LedgerPort"), List.of(), List.of())),
            null, null, null);

        final StepConsequence confirm = StepConsequence.of("a.ConfirmStep", useCases, relations, edges, List.of());
        final StepConsequence without = StepConsequence.of("a.Other", useCases, relations, edges, List.of());

        assertThat(confirm.useCases()).containsExactly("a.Task");
        assertThat(confirm.ports()).containsExactly("a.AddressPort");
        assertThat(confirm.adapters()).containsExactly("a.AddressAdapter");
        assertThat(confirm.endpoints()).containsExactly(new ExportedViews.Endpoint("EXTERNAL_SYSTEM", "AddressClient",
            null, "UNKNOWN", null));
        assertThat(without.ports()).isEmpty();
        assertThat(StepConsequence.of("a.CloseStep", useCases, relations, edges, List.of()).endpoints())
            .containsExactly(LEDGER);
        assertThat(StepConsequence.of("a.CloseStep", useCases, relations, edges, List.of("ledger.booked"))
            .endpoints()).containsExactly(LEDGER, new ExportedViews.Endpoint("CHANNEL", "ledger.booked", null, "SEND",
                null));
        assertThat(StepConsequence.of("a.Other", useCases, relations, edges, List.of("ledger.booked")).endpoints())
            .extracting(ExportedViews.Endpoint::name).containsExactly("ledger.booked");
    }

    @Test
    @DisplayName("proposes one worker pattern per registering class")
    void shouldProposeWorkers() {
        final OpenPerformer open = new OpenPerformer(TypeRef.of("a.Workers"), "open", "a/Workers.java", 12, "x");

        assertThat(WorkerProposal.lines(List.of(open, open))).containsExactly("processes:", "  workers:",
            "    - registeredBy: a.Workers",
            "      workType: \"<configuration key of the work type, * for one segment>\"", "      kind: step");
        assertThat(WorkerProposal.lines(List.of())).isEmpty();
        assertThat(WorkerProposal.lines(null)).isEmpty();
    }
}
