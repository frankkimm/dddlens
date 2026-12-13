package de.kimmlingen.dddlens.domain.documentation;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.process.ElementKind;
import de.kimmlingen.dddlens.domain.process.Process;
import de.kimmlingen.dddlens.domain.process.ProcessAssembly;
import de.kimmlingen.dddlens.domain.process.ProcessCode;
import de.kimmlingen.dddlens.domain.process.ProcessCode.NamedValue;
import de.kimmlingen.dddlens.domain.process.ProcessCode.Performer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessDeployment;
import de.kimmlingen.dddlens.domain.process.ProcessCode.TypeSource;
import de.kimmlingen.dddlens.domain.process.ProcessDelivery;
import de.kimmlingen.dddlens.domain.process.ProcessElement;
import de.kimmlingen.dddlens.domain.process.ProcessFacts;
import de.kimmlingen.dddlens.domain.process.ProcessModel;
import de.kimmlingen.dddlens.domain.process.StepCall;
import de.kimmlingen.dddlens.domain.process.Work;
import de.kimmlingen.dddlens.domain.source.SourceRef;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Section of the processes")
class ProcessSectionTest {

    private static final Path FILE = Path.of("shop", "src", "main", "resources", "bpmn", "order.bpmn")
        .toAbsolutePath().normalize();

    private static ProcessFacts facts() {
        final Process order = new Process("order", "Order", true, List.of(
            ProcessElement.of("ship", "Ship", ElementKind.SERVICE_TASK).withWork(new Work("order.ship", false, null,
                List.of(), null)), ProcessElement.of("note", "Note", ElementKind.ANNOTATION)), List.of());
        final ProcessModel model = new ProcessModel(new ProcessModel.Origin("orders", null), "bpmn/order.bpmn",
            List.of(order), List.of(), List.of(), List.of(), List.of(), true, List.of(), "", Map.of("ship", 12))
                .withFile(FILE);
        return ProcessAssembly.assemble("orders", List.of(model), new ProcessCode(List.of(new Performer(TypeRef.of(
            "com.acme.order.ShipWorker"), "handle", new NamedValue("order.ship", TypeSource.CONSTANT,
                "com.acme.order.Jobs.SHIP"),
            Performer.Kind.STEP, 21)), List.of(new ProcessDeployment(TypeRef.of("com.acme.order.Deployer"), List.of(
                "classpath:bpmn/order.bpmn"), List.of(), TypeSource.LITERAL)), List.of(), List.of()),
            new ArrayList<>());
    }

    @Test
    @DisplayName("anchors each element, shows the drawing and links elements to their lines and performers")
    void shouldAnchorAndLink() {
        final Set<String> anchors = new HashSet<>(Set.of("process-order"));

        final List<Section> sections = ProcessSection.build(SectionId.PROCESSES, facts(), anchors::add)
            .orElseThrow();

        assertThat(sections).singleElement().satisfies(section -> {
            assertThat(section.anchor()).isEqualTo("process-order-2");
            assertThat(section.blocks()).hasSize(4);
            assertThat(section.blocks().get(2)).isEqualTo(new Block.DiagramRef("process:order",
                Text.of(TextKey.CAPTION_PROCESS, "Order")));
            final Block.Table table = (Block.Table) section.blocks().get(3);
            assertThat(table.rows()).singleElement().satisfies(row -> {
                assertThat(row.getFirst().anchor()).isEqualTo("process-order-ship");
                assertThat(SourceRef.parse(row.getFirst().link())).contains(SourceRef.file(FILE.toString(), 12));
                assertThat(SourceRef.parse(row.get(2).link())).contains(SourceRef.type("com.acme.order.Jobs", 0));
                assertThat(SourceRef.parse(row.get(3).link())).contains(SourceRef.type("com.acme.order.ShipWorker",
                    21));
            });
        });
        assertThat(ProcessSection.build(SectionId.PROCESSES, ProcessFacts.NONE, anchors::add)).isEmpty();
    }

    @Test
    @DisplayName("names the environments of a deployed process, each linked to the tree of resources there")
    void shouldNameTheDeliveries() {
        final ProcessFacts facts = facts().withDeliveries(List.of(new ProcessDelivery("test", "orders-test",
            "orders 1.2.0", "orders", "shop", DeploymentSections.treeLink("test", "orders")), new ProcessDelivery(
            "prod", null, null, null, null)));

        final Block.Table table = ProcessSection.build(SectionId.PROCESSES, facts, anchor -> true).orElseThrow()
            .getFirst().blocks().stream().filter(Block.Table.class::isInstance).map(Block.Table.class::cast)
            .findFirst().orElseThrow();

        assertThat(table.rows().getLast().getFirst().link()).isNull();
        assertThat(table.rows().getFirst()).satisfies(row -> {
            assertThat(row.getFirst().link()).isEqualTo(DeploymentSections.treeLink("test", "orders"));
            assertThat(row).hasSize(5);
        });
    }

    @Test
    @DisplayName("links a call activity to the process it starts, here or in another application")
    void shouldLinkCalledProcesses() {
        final Process order = new Process("order", "Order", true, List.of(ProcessElement.of("pay", "Pay",
            ElementKind.CALL_ACTIVITY).withDetails("payment", null, List.of(), List.of()), ProcessElement.of("again",
                "Again", ElementKind.CALL_ACTIVITY).withDetails("order", null, List.of(), List.of()), ProcessElement
                    .of("lost", "Lost", ElementKind.CALL_ACTIVITY).withDetails("lost", null, List.of(), List.of())),
            List.of());
        final ProcessModel model = new ProcessModel(new ProcessModel.Origin("orders", null), "bpmn/order.bpmn",
            List.of(order), List.of(), List.of(), List.of(), List.of(), true, List.of(), "");
        final ProcessFacts assembled = ProcessAssembly.assemble("orders", List.of(model), ProcessCode.NONE,
            new ArrayList<>());
        final ProcessFacts facts = assembled.rebound(assembled.bindings(), List.of(new ProcessFacts.CalledProcess(
            "payment", "billing", "payment")));

        final List<Section> sections = ProcessSection.build(SectionId.PROCESSES, facts, anchor -> true)
            .orElseThrow();

        final Block.Table table = sections.getFirst().blocks().stream().filter(Block.Table.class::isInstance)
            .map(Block.Table.class::cast).findFirst().orElseThrow();
        assertThat(table.rows()).extracting(row -> row.get(5).link()).containsExactly(
            "page:billing#process-payment", "#process-order", null);
    }

    @Test
    @DisplayName("names the use case a performer leads to and links it to its picture")
    void shouldNameTheUseCaseOfAPerformer() {
        final List<Section> sections = ProcessSection.build(SectionId.PROCESSES, facts(), anchor -> true,
            performer -> performer.equals("com.acme.order.ShipWorker")
                ? List.of(new ProcessSection.UseCaseLink("ShipOrder", "#use-case-shiporder")) : List.of())
            .orElseThrow();

        final Block.Table table = (Block.Table) sections.getFirst().blocks().get(3);
        assertThat(table.rows().getFirst().get(4)).isEqualTo(Cell.code("ShipOrder").linked("#use-case-shiporder"));
        assertThat(ProcessSection.build(SectionId.PROCESSES, null, anchor -> true)).isEmpty();
    }

    @Test
    @DisplayName("names per step the systems it calls with interface or channel, client and sequence diagram")
    void shouldNameTheSystemsAStepCalls() {
        final ProcessFacts facts = facts().withStepCalls(List.of(
            new StepCall("order", "ship", "inventory", true, "com.acme.stock.StockApi", "com.acme.order.StockClient",
                false, "orders"),
            new StepCall("order", "ship", "carrier", false, "parcels", null, true, "orders"),
            new StepCall("order", "ship", "bank", false, null, "com.acme.pay.BankClient", false, "payments")));

        final List<Block> blocks = ProcessSection.build(SectionId.PROCESSES, facts, anchor -> true,
            performer -> List.of(new ProcessSection.UseCaseLink("ShipOrder", "#use-case-shiporder",
                "diagram:sequence-ShipOrder"))).orElseThrow().getFirst().blocks();

        final int index = blocks.indexOf(new Block.Paragraph(Text.of(TextKey.PROCESS_STEP_CALLS)));
        assertThat(index).isPositive();
        final Block.Table table = (Block.Table) blocks.get(index + 1);
        assertThat(table.rows()).hasSize(3);
        assertThat(table.rows().get(0)).satisfies(row -> {
            assertThat(row.get(0)).isEqualTo(Cell.of("Ship").linked("#" + ProcessSection.anchor("order", "ship")));
            assertThat(row.get(1)).isEqualTo(Cell.of("bank"));
            assertThat(row.get(3)).isEqualTo(Cell.code("BankClient"));
            assertThat(row.get(4)).isEqualTo(Cell.of(TextKey.LINK_SEQUENCE).linked("diagram:sequence-ShipOrder"));
        });
        assertThat(table.rows().get(1)).satisfies(row -> {
            assertThat(row.get(1)).isEqualTo(Cell.of("carrier"));
            assertThat(row.get(2)).isEqualTo(Cell.code("parcels"));
            assertThat(row.get(3)).isEqualTo(Cell.of(""));
        });
        assertThat(table.rows().get(2)).satisfies(row -> {
            assertThat(row.get(1)).isEqualTo(Cell.of("inventory").linked("page:inventory"));
            assertThat(row.get(2)).isEqualTo(Cell.code("StockApi"));
            assertThat(row.get(3).link()).isNotNull();
        });
        assertThat(ProcessSection.build(SectionId.PROCESSES, facts(), anchor -> true).orElseThrow().getFirst()
            .blocks()).doesNotContain(new Block.Paragraph(Text.of(TextKey.PROCESS_STEP_CALLS)));
    }
}
