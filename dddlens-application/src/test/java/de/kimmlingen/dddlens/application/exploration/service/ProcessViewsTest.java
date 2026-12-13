package de.kimmlingen.dddlens.application.exploration.service;

import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.model.view.ViewSamples;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.process.ProcessDelivery;
import de.kimmlingen.dddlens.domain.process.StepCall;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Views of the processes of an application")
class ProcessViewsTest {

    private static final LoadedApplication ORDER = ViewSamples.withProcesses().application("order").orElseThrow();

    @Test
    @DisplayName("lists the processes with versions and bound steps")
    void shouldListTheProcesses() {
        final View.Processes view = ProcessViews.processes(ORDER);

        assertThat(view.application().id()).isEqualTo("order");
        assertThat(view.processes()).singleElement().satisfies(row -> {
            assertThat(row.ref().kind()).isEqualTo(ElementRef.Kind.PROCESS);
            assertThat(row.ref().id()).isEqualTo("shipping");
            assertThat(row.versions()).isEqualTo(1);
            assertThat(row.steps()).isEqualTo(1);
            assertThat(row.bound()).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("shows the elements of a process with work type, performer and details, without annotations")
    void shouldShowTheElements() {
        final View.ProcessDetail view = ProcessViews.process(ORDER, "shipping@1");

        assertThat(view.version()).isEqualTo(1);
        assertThat(view.versions()).singleElement().satisfies(version -> assertThat(version.leading()).isTrue());
        assertThat(view.elements()).extracting(row -> row.ref().id()).containsExactly("shipping#pick",
            "shipping#sent", "shipping#failed");
        final View.ProcessElementRow pick = view.elements().getFirst();
        assertThat(pick.workType()).isEqualTo("shipping.pick");
        assertThat(pick.needsCode()).isTrue();
        assertThat(pick.performers()).singleElement().satisfies(performer -> {
            assertThat(performer.type().id()).isEqualTo("com.acme.order.PickWorker");
            assertThat(performer.method()).isEqualTo("pick");
            assertThat(performer.application()).isEqualTo("order");
        });
        assertThat(view.elements().get(1).event()).isEqualTo("message");
        assertThat(view.elements().get(1).details()).containsExactly("✉ parcel.sent");
        assertThat(view.elements().get(2).details()).containsExactly("⚡ NO_STOCK");
    }

    @Test
    @DisplayName("names the deliveries of a deployed process, each environment and chart leading to its page")
    void shouldNameTheDeliveries() {
        final LoadedApplication deployed = ViewSamples.withDeployedProcesses().application("order").orElseThrow();
        final List<ProcessDelivery> deliveries = List.of(new ProcessDelivery("test", "order-test", "order 1.0.0",
            "order", "shop"));

        final View.ProcessDetail view = ProcessViews.process(deployed, "shipping", List.of(), deliveries);

        assertThat(view.deliveries()).singleElement().satisfies(row -> {
            assertThat(row.environment()).isEqualTo(new ElementRef(ElementRef.Kind.ENVIRONMENT, null, "test",
                "test"));
            assertThat(row.chart()).isEqualTo(new ElementRef(ElementRef.Kind.CHART, "order", "test",
                "order 1.0.0 · test"));
            assertThat(row.definition()).isEqualTo("order-test");
            assertThat(row.release()).isEqualTo("order");
            assertThat(row.namespace()).isEqualTo("shop");
        });
        assertThat(ProcessViews.process(ORDER, "shipping", List.of(), deliveries).deliveries()).isEmpty();
    }

    @Test
    @DisplayName("names per step the systems it calls with offered interface or channel and the client")
    void shouldNameTheSystemsAStepCalls() {
        final List<StepCall> calls = List.of(new StepCall("shipping", "pick", "billing", true,
            "com.example.billing.api.PaymentApi", ViewSamples.PAYMENT_CLIENT, false, "order"), new StepCall("shipping",
                "pick", "carrier", false, "parcels", null, true, "order"), new StepCall("shipping", "pick", "bank",
                    false, "com.bank.Api", "com.example.order.adapter.out.BankClient", false, "order"));

        final View.ProcessElementRow pick = ProcessViews.process(ORDER, "shipping", List.of(), List.of(), calls)
            .elements().getFirst();

        assertThat(pick.calls()).extracting(View.ProcessCallRow::label).containsExactly("bank (Api)",
            "billing (PaymentApi)", "carrier (parcels)");
        assertThat(pick.calls().get(0)).satisfies(call -> {
            assertThat(call.participant()).isEqualTo(new ElementRef(ElementRef.Kind.EXTERNAL, null, "bank", "bank"));
            assertThat(call.target()).isNull();
            assertThat(call.client()).isEqualTo(new ElementRef(ElementRef.Kind.INTERFACE, "order",
                "com.example.order.adapter.out.BankClient", "BankClient"));
        });
        assertThat(pick.calls().get(1)).satisfies(call -> {
            assertThat(call.participant()).isEqualTo(ElementRef.application("billing"));
            assertThat(call.target()).isEqualTo(new ElementRef(ElementRef.Kind.INTERFACE, "billing",
                "com.example.billing.api.PaymentApi", "PaymentApi"));
        });
        assertThat(pick.calls().get(2)).satisfies(call -> {
            assertThat(call.target()).isEqualTo(new ElementRef(ElementRef.Kind.CHANNEL, null, "parcels", "parcels"));
            assertThat(call.client()).isNull();
        });
        assertThat(ProcessViews.step(ORDER, "shipping", "pick", calls).element().calls()).hasSize(3);
        assertThat(ProcessViews.process(ORDER, "shipping").elements().getFirst().calls()).isEmpty();
    }

    @Test
    @DisplayName("rejects an unknown process and an unknown version")
    void shouldRejectUnknownProcessesAndVersions() {
        assertThatThrownBy(() -> ProcessViews.process(ORDER, "billing")).isInstanceOf(DddlensException.class)
            .hasMessageContaining("Unknown process billing");
        assertThatThrownBy(() -> ProcessViews.process(ORDER, "shipping@2")).isInstanceOf(DddlensException.class)
            .hasMessageContaining("Unknown version shipping@2");
        assertThatThrownBy(() -> ProcessViews.process(ORDER, "shipping@x")).isInstanceOf(DddlensException.class);
    }

    @Test
    @DisplayName("reads the copy of a version next to the model export")
    void shouldReadTheCopyOfTheModel() {
        final View.ProcessModelText text = ProcessViews.model(ORDER, "shipping", new Copies("<definitions/>"));

        assertThat(text.version()).isEqualTo(1);
        assertThat(text.text()).isEqualTo("<definitions/>");
        assertThatThrownBy(() -> ProcessViews.model(ORDER, "shipping", new Copies(null)))
            .isInstanceOf(DddlensException.class).hasMessageContaining("processes/shipping.bpmn");
    }

    @Test
    @DisplayName("follows the performer of a step into use cases, ports, adapters and endpoints")
    void shouldFollowThePerformerOfAStep() {
        final LoadedApplication order = ViewSamples.withProcesses(ViewSamples.CONTROLLER).application("order")
            .orElseThrow();

        final View.ProcessStep step = ProcessViews.step(order, "shipping", "pick");

        assertThat(step.ref().id()).isEqualTo("shipping#pick");
        assertThat(step.process().id()).isEqualTo("shipping");
        assertThat(step.chains()).singleElement().satisfies(chain -> {
            assertThat(chain.performer().id()).isEqualTo(ViewSamples.CONTROLLER);
            assertThat(chain.useCases()).extracting(ElementRef::id).containsExactly(ViewSamples.PLACE);
            assertThat(chain.ports()).extracting(ElementRef::id).containsExactly(ViewSamples.PORT);
            assertThat(chain.adapters()).hasSize(1);
            assertThat(chain.endpoints()).extracting(ElementRef::kind).containsExactly(ElementRef.Kind.TABLE,
                ElementRef.Kind.CHANNEL, ElementRef.Kind.EXTERNAL);
        });
        assertThatThrownBy(() -> ProcessViews.step(order, "shipping", "missing"))
            .isInstanceOf(DddlensException.class).hasMessageContaining("Unknown step missing");
    }

    @Test
    @DisplayName("lists the performers with their steps and the open ones with a proposal")
    void shouldListThePerformers() {
        final View.Performers view = ProcessViews.performers(ORDER);

        assertThat(view.performers()).singleElement().satisfies(row -> {
            assertThat(row.type().id()).isEqualTo("com.acme.order.PickWorker");
            assertThat(row.workType()).isEqualTo("shipping.pick");
            assertThat(row.basis()).isEqualTo("literal");
            assertThat(row.steps()).extracting(ElementRef::label).containsExactly("Pick goods");
            assertThat(row.useCases()).isEmpty();
        });
        assertThat(view.open()).singleElement().satisfies(open -> {
            assertThat(open.file()).isEqualTo("com/acme/order/Workers.java");
            assertThat(open.line()).isEqualTo(9);
        });
        assertThat(view.proposal()).contains("    - registeredBy: com.acme.order.Workers");
    }

    /** Answers the copy of {@code processes/shipping.bpmn} next to the export. */
    private record Copies(String text) implements TextFilePort {

        @Override
        public Optional<String> read(final Path file) {
            return file.endsWith(Path.of("processes", "shipping.bpmn")) && file.startsWith(ORDER.exportFile()
                .toAbsolutePath().getParent()) ? Optional.ofNullable(text) : Optional.empty();
        }

        @Override
        public List<Path> write(final Path directory, final List<Document> documents) {
            return List.of();
        }
    }
}
