package de.kimmlingen.dddlens.adapter.out.bpmn;

import de.kimmlingen.dddlens.adapter.out.bpmn.zeebe.ZeebeDialect;
import de.kimmlingen.dddlens.application.process.port.out.ProcessModelPort;
import de.kimmlingen.dddlens.application.rolemodel.model.ProcessModelSource;
import de.kimmlingen.dddlens.domain.process.ElementKind;
import de.kimmlingen.dddlens.domain.process.EventDefinition;
import de.kimmlingen.dddlens.domain.process.Process;
import de.kimmlingen.dddlens.domain.process.ProcessElement;
import de.kimmlingen.dddlens.domain.process.ProcessModel;
import de.kimmlingen.dddlens.domain.process.Timer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Reading BPMN models")
class BpmnProcessModelAdapterTest {

    private final BpmnProcessModelAdapter adapter = new BpmnProcessModelAdapter(List.of(new ZeebeDialect()));

    @TempDir
    private Path temp;

    private static Path fixtures() throws URISyntaxException {
        return Path.of(BpmnProcessModelAdapterTest.class.getResource("/bpmn/order-fulfilment.bpmn").toURI())
            .getParent();
    }

    private ProcessModel order() throws URISyntaxException {
        return adapter.read("shop", List.of(fixtures()), List.of()).models().stream()
            .filter(model -> model.path().equals("order-fulfilment.bpmn")).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("reads processes, elements, flows, collaboration, messages, errors and layout")
    void shouldReadModel() throws URISyntaxException {
        final ProcessModel model = order();

        assertThat(model.hasLayout()).isTrue();
        assertThat(model.notes()).isEmpty();
        assertThat(model.participants()).hasSize(2);
        assertThat(model.external("Participant_customer")).isTrue();
        assertThat(model.messageFlows()).singleElement().satisfies(flow ->
            assertThat(flow.message()).isEqualTo("Message_paid"));
        assertThat(model.message("Message_paid")).hasValueSatisfying(message ->
            assertThat(message.correlation()).isEqualTo("=orderId"));
        assertThat(model.error("Error_shipping")).hasValueSatisfying(error ->
            assertThat(error.code()).isEqualTo("SHIPPING_FAILED"));
        final Process process = model.processes().getFirst();
        assertThat(process.executable()).isTrue();
        assertThat(process.flows()).hasSize(8);
        assertThat(process.flows().get(2).readVariables()).containsExactly("inStock", "priority");
        assertThat(process.element("Task_invoice")).hasValueSatisfying(element -> {
            assertThat(element.parent()).isEqualTo("Sub_invoice");
            assertThat(element.work().dynamic()).isTrue();
        });
        assertThat(process.element("Event_sub_cancel").map(ProcessElement::kind))
            .contains(ElementKind.EVENT_SUB_PROCESS);
        assertThat(process.element("Start_cancel").map(ProcessElement::message)).contains("Message_cancel");
        assertThat(process.element("Boundary_failed")).hasValueSatisfying(element -> {
            assertThat(element.attachedTo()).isEqualTo("Call_shipping");
            assertThat(element.eventDefinition()).isEqualTo(EventDefinition.ERROR);
            assertThat(element.error()).isEqualTo("Error_shipping");
        });
        assertThat(process.element("Boundary_timeout").map(ProcessElement::timer))
            .contains(new Timer(Timer.Kind.DURATION, "P2D"));
        assertThat(process.element("Note_1").map(ProcessElement::name)).contains("Checked daily");
        assertThat(model.text()).contains("order-fulfilment");
        assertThat(model.line("Task_check")).contains(15);
        assertThat(model.line("Message_paid")).isPresent();
        assertThat(model.line("missing")).isEmpty();
    }

    @Test
    @DisplayName("the Zeebe dialect reads job types, listeners, assignment, called elements and variables")
    void shouldReadZeebe() throws URISyntaxException {
        final Process process = order().processes().getFirst();

        assertThat(process.element("Task_check")).hasValueSatisfying(element -> {
            assertThat(element.work().workType()).isEqualTo("order.check-stock");
            assertThat(element.work().retries()).isEqualTo("3");
            assertThat(element.reads()).containsExactly("order");
            assertThat(element.writes()).containsExactly("inStock");
        });
        assertThat(process.element("Task_review")).hasValueSatisfying(element -> {
            assertThat(element.work().companions()).singleElement().satisfies(companion -> {
                assertThat(companion.eventType()).isEqualTo("creating");
                assertThat(companion.workType()).isEqualTo("order.review-created");
            });
            assertThat(element.work().assignment().candidateGroups()).isEqualTo("sales");
        });
        assertThat(process.element("Task_discount")).hasValueSatisfying(element -> {
            assertThat(element.decision()).isEqualTo("discount");
            assertThat(element.writes()).containsExactly("discount");
        });
        assertThat(process.element("Call_shipping").map(ProcessElement::calledProcess)).contains("shipping");
        assertThat(process.workTypes()).containsExactlyInAnyOrder("order.check-stock", "order.review-created");
    }

    @Test
    @DisplayName("an incomplete model is read with notes; every kind of element is known")
    void shouldNoteIncompleteModel() throws URISyntaxException {
        final ProcessModel model = adapter.read("shop", List.of(fixtures()), List.of()).models().stream()
            .filter(found -> found.fileName().startsWith("incomplete")).findFirst().orElseThrow();

        assertThat(model.path()).isEqualTo("incomplete model+ä.bpmn");
        assertThat(model.notes()).contains("Task_empty: the job type is empty", "Task_empty: the retries are empty",
            "Task_empty: a property without name", "Message_1x8d9q: the correlation key is empty",
            "no executable process", "no layout, the picture is laid out by dddlens");
        assertThat(model.message("Message_1x8d9q")).hasValueSatisfying(message ->
            assertThat(message.placeholder()).isTrue());
        final Process process = model.processes().getFirst();
        assertThat(process.element("Task_empty").map(element -> element.work().workType())).isEmpty();
        assertThat(process.element("Task_script")).hasValueSatisfying(element -> {
            assertThat(element.reads()).containsExactly("a", "b");
            assertThat(element.writes()).containsExactly("sum");
        });
        assertThat(process.elements()).extracting(ProcessElement::kind).contains(ElementKind.MANUAL_TASK,
            ElementKind.SEND_TASK, ElementKind.TASK, ElementKind.GATEWAY_PARALLEL, ElementKind.GATEWAY_INCLUSIVE,
            ElementKind.GATEWAY_EVENT_BASED, ElementKind.GATEWAY_COMPLEX, ElementKind.INTERMEDIATE_THROW_EVENT,
            ElementKind.SUB_PROCESS, ElementKind.RECEIVE_TASK, ElementKind.SCRIPT_TASK);
        assertThat(process.elements()).extracting(ProcessElement::eventDefinition).contains(EventDefinition.SIGNAL,
            EventDefinition.TERMINATE, EventDefinition.ESCALATION, EventDefinition.CONDITIONAL, EventDefinition.LINK,
            EventDefinition.COMPENSATION, EventDefinition.CANCEL, EventDefinition.TIMER);
        assertThat(process.element("Catch_date").map(ProcessElement::timer))
            .contains(new Timer(Timer.Kind.DATE, "2027-01-01T00:00:00Z"));
        assertThat(process.element("Catch_cycle").map(ProcessElement::timer))
            .contains(new Timer(Timer.Kind.CYCLE, "R3/PT1H"));
    }

    @Test
    @DisplayName("a pool referring to an empty process that is not executable is a partner outside the model")
    void shouldReadBlackBoxPoolsAsOutside() throws Exception {
        Files.writeString(temp.resolve("pools.bpmn"), """
            <?xml version="1.0" encoding="UTF-8"?>
            <bpmn:definitions xmlns:bpmn="http://www.omg.org/spec/BPMN/20100524/MODEL" id="d">
              <bpmn:collaboration id="c">
                <bpmn:participant id="Own" processRef="order" />
                <bpmn:participant id="Bank" name="Bank" processRef="Process_bank" />
                <bpmn:participant id="Draft" processRef="draft" />
                <bpmn:messageFlow id="f" sourceRef="Bank" targetRef="paid" />
              </bpmn:collaboration>
              <bpmn:process id="Process_bank" isExecutable="false" />
              <bpmn:process id="draft" isExecutable="false"><bpmn:startEvent id="s" /></bpmn:process>
              <bpmn:process id="order" isExecutable="true">
                <bpmn:receiveTask id="paid" />
              </bpmn:process>
            </bpmn:definitions>
            """);

        final ProcessModel model = adapter.read("shop", List.of(temp), List.of()).models().getFirst();

        assertThat(model.processes()).extracting(Process::id).containsExactly("draft", "order");
        assertThat(model.external("Bank")).isTrue();
        assertThat(model.external("Draft")).isFalse();
        assertThat(model.external("Own")).isFalse();
    }

    @Test
    @DisplayName("an expression with a long text in quotes names its variables")
    void shouldReadVariablesBesideLongTexts() {
        final String prompt = "a \\\"quoted\\\" line. ".repeat(20_000);

        assertThat(new ZeebeDialect().variables("=\"" + prompt + "\" + customer.name + upper(\"x\")"))
            .containsExactly("customer");
    }

    @Test
    @DisplayName("broken files, document types and other XML are reported as unreadable")
    void shouldReportUnreadable() throws URISyntaxException {
        final ProcessModelPort.ModelsRead read = adapter.read("shop", List.of(fixtures()), List.of());

        assertThat(read.models()).hasSize(2);
        assertThat(read.unreadable()).extracting(ProcessModelPort.Unreadable::path)
            .containsExactlyInAnyOrder("broken.bpmn", "entity.bpmn", "not-bpmn.bpmn");
        assertThat(read.unreadable()).filteredOn(entry -> entry.path().equals("entity.bpmn")).singleElement()
            .satisfies(entry -> assertThat(entry.reason()).containsIgnoringCase("document type"));
        assertThat(read.unreadable()).filteredOn(entry -> entry.path().equals("not-bpmn.bpmn")).singleElement()
            .satisfies(entry -> assertThat(entry.reason()).isEqualTo("no BPMN 2.0 definitions"));
    }

    @Test
    @DisplayName("models are found in archives, single files and further sources; a path counts once")
    void shouldFindModelsInArchivesAndFurtherSources() throws IOException, URISyntaxException {
        final byte[] order = Files.readAllBytes(fixtures().resolve("order-fulfilment.bpmn"));
        final Path jar = temp.resolve("models.jar");
        try (OutputStream out = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("processes/order.bpmn"));
            zip.write(order);
            zip.putNextEntry(new ZipEntry("processes/readme.txt"));
            zip.write(new byte[] {1});
        }
        final Path folder = Files.createDirectories(temp.resolve("classes/processes"));
        Files.write(folder.resolve("order.bpmn"), order);
        Files.createDirectories(temp.resolve("classes/node_modules"));
        Files.write(temp.resolve("classes/node_modules/skip.bpmn"), order);
        final Path single = Files.write(temp.resolve("full.bpmn20.xml"), order);

        final ProcessModelPort.ModelsRead read = adapter.read("shop", List.of(jar, temp.resolve("classes")),
            List.of(new ProcessModelSource("models", single)));

        assertThat(read.unreadable()).isEmpty();
        assertThat(read.models()).extracting(model -> model.origin().label() + ":" + model.path())
            .containsExactly("shop:processes/order.bpmn", "models:full.bpmn20.xml");
        assertThat(ProcessFileFinder.find(temp.resolve("missing"))).isEmpty();
    }

    @Test
    @DisplayName("names for a model compiled outside the project its file among the resources of the project")
    void shouldFindTheSourceOfAModelCompiledElsewhere() throws IOException, URISyntaxException {
        final byte[] order = Files.readAllBytes(fixtures().resolve("order-fulfilment.bpmn"));
        final Path project = temp.resolve("shop");
        final Path source = Files.createDirectories(project.resolve("order/src/main/resources/processes"))
            .resolve("order.bpmn");
        Files.write(source, order);
        // the same path in another module, which the name of the folder of the classes tells apart
        Files.write(Files.createDirectories(project.resolve("billing/src/main/resources/processes"))
            .resolve("order.bpmn"), order);
        Files.createDirectories(project.resolve("target/src/main/resources/processes"));
        final Path classes = Files.createDirectories(temp.resolve("dddlens-sources-1/order/target/classes"));
        Files.write(Files.createDirectories(classes.resolve("processes")).resolve("order.bpmn"), order);

        final ProcessModel model = adapter.read("shop", List.of(classes), List.of(), project).models().getFirst();

        assertThat(model.file()).isEqualTo(source.toAbsolutePath().normalize());
        assertThat(BpmnProcessModelAdapter.source(classes.resolve("processes/order.bpmn"), "processes/order.bpmn",
            temp.resolve("elsewhere"))).isEqualTo(classes.resolve("processes/order.bpmn"));
        assertThat(adapter.read("shop", List.of(classes), List.of()).models().getFirst().file())
            .isEqualTo(classes.resolve("processes/order.bpmn"));
    }
}
