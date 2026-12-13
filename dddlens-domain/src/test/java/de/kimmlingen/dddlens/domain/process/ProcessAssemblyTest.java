package de.kimmlingen.dddlens.domain.process;

import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.process.ProcessCode.NamedValue;
import de.kimmlingen.dddlens.domain.process.ProcessCode.OpenPerformer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.Performer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessCodeUse;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessDeployment;
import de.kimmlingen.dddlens.domain.process.ProcessCode.TypeSource;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.StepBinding;
import de.kimmlingen.dddlens.domain.process.ProcessParts.MessageFlow;
import de.kimmlingen.dddlens.domain.process.ProcessParts.Participant;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessError;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessFlow;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessMessage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Process assembly")
class ProcessAssemblyTest {

    private static final ProcessModel.Origin OWN = new ProcessModel.Origin("orders", null);

    private static final ProcessModel.Origin FURTHER = new ProcessModel.Origin("orders", "models");

    private static final TypeRef WORKER = TypeRef.of("com.acme.order.in.ShipWorker");

    private static ProcessElement task(final String id, final String type) {
        return ProcessElement.of(id, id + " name", ElementKind.SERVICE_TASK).withWork(new Work(type, type != null
            && type.startsWith("="), null, List.of(), null));
    }

    private static ProcessModel model(final ProcessModel.Origin origin, final String path, final Process... processes) {
        return new ProcessModel(origin, path, List.of(processes), List.of(), List.of(), List.of(), List.of(), true,
            List.of(), "<definitions/>");
    }

    private static Performer performer(final String type) {
        return new Performer(WORKER, "handle", new NamedValue(type, TypeSource.CONSTANT), Performer.Kind.STEP);
    }

    private static ProcessDeployment deploys(final String resource) {
        return new ProcessDeployment(TypeRef.of("com.acme.order.Deployer"), List.of(resource), List.of(),
            TypeSource.LITERAL);
    }

    @Test
    @DisplayName("a step is bound to the performer of its work type")
    void shouldBindStepByWorkType() {
        final Process order = new Process("order", "Order", true, List.of(task("ship", "order.ship")), List.of());
        final List<Finding> findings = new ArrayList<>();

        final ProcessFacts facts = ProcessAssembly.assemble("orders", List.of(model(OWN, "bpmn/order.bpmn", order)),
            new ProcessCode(List.of(performer("order.ship")), List.of(deploys("classpath:bpmn/*.bpmn")), List.of(),
                List.of()), findings);

        assertThat(facts.entries()).singleElement().satisfies(entry -> {
            assertThat(entry.deployed()).isTrue();
            assertThat(entry.deployedBy()).containsExactly("orders");
        });
        assertThat(facts.bindings(("order"), "ship")).singleElement().satisfies(binding -> {
            assertThat(binding.origin()).isEqualTo(StepBinding.Origin.WORK_TYPE);
            assertThat(binding.typeSource()).isEqualTo(TypeSource.CONSTANT);
        });
        assertThat(findings).isEmpty();
    }

    @Test
    @DisplayName("a step without code, a performer without step and an open work type are reported")
    void shouldReportUnboundWork() {
        final Process order = new Process("order", null, true, List.of(task("ship", "order.ship"),
            task("bill", "=type")), List.of());
        final List<Finding> findings = new ArrayList<>();

        ProcessAssembly.assemble("orders", List.of(model(OWN, "order.bpmn", order)), new ProcessCode(
            List.of(performer("order.pack")), List.of(deploys("order")), List.of(), List.of(new OpenPerformer(WORKER,
                "start", "ShipWorker.java", 12, "a value of a map"))), findings);

        assertThat(findings).extracting(Finding::category).containsExactlyInAnyOrder(
            FindingCategory.PROCESS_STEP_WITHOUT_CODE, FindingCategory.PERFORMER_WITHOUT_STEP,
            FindingCategory.PROCESS_WORK_TYPE_OPEN, FindingCategory.PROCESS_WORK_TYPE_OPEN);
    }

    @Test
    @DisplayName("versions with one identifier form one process; the deployed one leads, the others are not deployed")
    void shouldGroupVersions() {
        final Process minimal = new Process("confirm", "Confirm", true, List.of(task("create", "confirm.create")),
            List.of());
        final Process detailed = new Process("confirm", "Confirm", true, List.of(task("create", "confirm.create"),
            task("archive", "confirm.archive")), List.of());
        final List<Finding> findings = new ArrayList<>();

        final ProcessFacts facts = ProcessAssembly.assemble("orders", List.of(model(FURTHER, "confirm-full.bpmn",
            detailed), model(OWN, "processes/confirm.bpmn", minimal)), new ProcessCode(List.of(performer(
                "confirm.create"), performer("confirm.archive")), List.of(deploys("processes/confirm.bpmn")),
                List.of(), List.of()), findings);

        assertThat(facts.entries()).singleElement().satisfies(entry -> {
            assertThat(entry.leading().model().path()).isEqualTo("processes/confirm.bpmn");
            assertThat(entry.others()).singleElement().satisfies(other -> assertThat(other.deployed()).isFalse());
            assertThat(entry.differences()).containsExactly("archive (confirm.archive) – models: confirm-full.bpmn");
        });
        assertThat(findings).singleElement().satisfies(finding -> {
            assertThat(finding.category()).isEqualTo(FindingCategory.PERFORMER_WITHOUT_STEP);
            assertThat(finding.arguments().get(2)).contains("models: confirm-full.bpmn");
        });
    }

    @Test
    @DisplayName("a deployment named only at run time deploys the own models, unless another deployment names them")
    void shouldDeployOwnModelsByUnnamedDeployment() {
        final Process confirm = new Process("confirm", "Confirm", true, List.of(), List.of());
        final Process archive = new Process("archive", "Archive", true, List.of(), List.of());
        final ProcessDeployment unnamed = new ProcessDeployment(TypeRef.of("com.acme.order.Deployer"), List.of(),
            List.of(), TypeSource.LITERAL);
        final List<ProcessModel> models = List.of(model(OWN, "processes/confirm.bpmn", confirm), model(FURTHER,
            "archive.bpmn", archive));

        final ProcessFacts alone = ProcessAssembly.assemble("orders", models, new ProcessCode(List.of(),
            List.of(unnamed), List.of(), List.of()), new ArrayList<>());
        final ProcessFacts named = ProcessAssembly.assemble("orders", models, new ProcessCode(List.of(),
            List.of(unnamed, deploys("other.bpmn")), List.of(), List.of()), new ArrayList<>());

        assertThat(unnamed.unnamed()).isTrue();
        assertThat(alone.entries()).extracting(entry -> entry.key(), ProcessFacts.ProcessEntry::deployed)
            .containsExactlyInAnyOrder(tuple("confirm", true), tuple("archive", false));
        assertThat(named.entries()).extracting(ProcessFacts.ProcessEntry::deployed).containsOnly(false);
    }

    @Test
    @DisplayName("versions without common identifier are grouped by their normalised names")
    void shouldGroupVersionsByName() {
        final Process first = new Process("Process_1", "Send Invoice", true, List.of(), List.of());
        final Process second = new Process("invoice", "send-invoice", true, List.of(), List.of());

        final ProcessFacts facts = ProcessAssembly.assemble("billing", List.of(model(OWN, "a.bpmn", first),
            model(FURTHER, "b.bpmn", second)), ProcessCode.NONE, new ArrayList<>());

        assertThat(facts.entries()).singleElement().satisfies(entry -> assertThat(entry.others()).hasSize(1));
        assertThat(ProcessVersions.normalized("Send Invoice")).isEqualTo("sendinvoice");
    }

    @Test
    @DisplayName("a process nobody deploys, incomplete models, missing called processes and unknown elements are reported")
    void shouldReportModelFindings() {
        final ProcessElement call = new ProcessElement("call", "Call", ElementKind.CALL_ACTIVITY, null, null, null,
            null, null, "missing", null, null, null, null, null);
        final Process order = new Process("order", "Order", true, List.of(call), List.of());
        final ProcessModel model = new ProcessModel(OWN, "order.bpmn", List.of(order), List.of(), List.of(),
            List.of(), List.of(), true, List.of("an empty property"), "");
        final List<Finding> findings = new ArrayList<>();

        ProcessAssembly.assemble("orders", List.of(model), new ProcessCode(List.of(), List.of(), List.of(
            new ProcessCodeUse(WORKER, "handle", ProcessCodeUse.Kind.USES_ELEMENT_ID, "CALL", TypeSource.METHOD)),
            List.of()), findings);

        assertThat(findings).extracting(Finding::category).containsExactlyInAnyOrder(
            FindingCategory.PROCESS_MODEL_INCOMPLETE, FindingCategory.PROCESS_NOT_DEPLOYED,
            FindingCategory.CALLED_PROCESS_MISSING, FindingCategory.PROCESS_ELEMENT_ID_UNKNOWN);
        assertThat(findings).filteredOn(finding -> finding.category() == FindingCategory.PROCESS_ELEMENT_ID_UNKNOWN)
            .singleElement().satisfies(finding -> assertThat(finding.arguments().get(2)).contains("differs only"));
    }

    @Test
    @DisplayName("elements named in the code, companions, messages, errors and variables are checked")
    void shouldCheckMessagesErrorsAndVariables() {
        final ProcessElement review = ProcessElement.of("review", "Review", ElementKind.USER_TASK).withWork(
            new Work(null, false, null, List.of(new Work.Companion("creating", "order.review.created")), null));
        final ProcessElement paid = new ProcessElement("paid", "Paid", ElementKind.INTERMEDIATE_CATCH_EVENT,
            EventDefinition.MESSAGE, null, null, null, null, null, null, "Message_paid", null, null, null);
        final ProcessElement external = new ProcessElement("answer", "Answer", ElementKind.INTERMEDIATE_CATCH_EVENT,
            EventDefinition.MESSAGE, null, null, null, null, null, null, "Message_answer", null, null, null);
        final ProcessElement failed = new ProcessElement("failed", "Failed", ElementKind.BOUNDARY_EVENT,
            EventDefinition.ERROR, null, "review", null, null, null, null, null, "Error_failed", null, null);
        final ProcessFlow flow = new ProcessFlow("f1", "review", "paid", null, "=approved", Set.of("approved"));
        final Process order = new Process("order", "Order", true, List.of(review, paid, external, failed),
            List.of(flow));
        final ProcessModel model = new ProcessModel(OWN, "order.bpmn", List.of(order), List.of(new Participant(
            "customer", "Customer", null)), List.of(new MessageFlow("m1", "customer", "answer", null,
            "Message_answer")), List.of(new ProcessMessage("Message_paid", "order.paid", "=id"), new ProcessMessage(
            "Message_answer", "order.answer", null)), List.of(new ProcessError("Error_failed", "Failed",
            "REVIEW_FAILED")), true, List.of(), "");
        final List<Finding> findings = new ArrayList<>();

        final ProcessFacts facts = ProcessAssembly.assemble("orders", List.of(model), new ProcessCode(List.of(
            new Performer(WORKER, "created", new NamedValue("order.review.created", TypeSource.LITERAL),
                Performer.Kind.COMPANION)), List.of(deploys("order.bpmn")), List.of(new ProcessCodeUse(WORKER,
                "handle", ProcessCodeUse.Kind.USES_ELEMENT_ID, "review", TypeSource.METHOD), new ProcessCodeUse(
                WORKER, "handle", ProcessCodeUse.Kind.THROWS_ERROR, "UNKNOWN", TypeSource.CONSTANT)), List.of()),
            findings);

        assertThat(facts.bindings("order", "review")).extracting(StepBinding::origin).containsExactlyInAnyOrder(
            StepBinding.Origin.COMPANION, StepBinding.Origin.ELEMENT_ID);
        assertThat(findings).extracting(Finding::category).containsExactlyInAnyOrder(
            FindingCategory.MESSAGE_WITHOUT_SENDER, FindingCategory.PROCESS_ERROR_UNUSED,
            FindingCategory.PROCESS_ERROR_UNKNOWN, FindingCategory.PROCESS_VARIABLE_UNSET);
        final ProcessFacts withCode = ProcessAssembly.assemble("orders", List.of(model), new ProcessCode(List.of(),
            List.of(deploys("order.bpmn")), List.of(new ProcessCodeUse(WORKER, "pay",
                ProcessCodeUse.Kind.PUBLISHES_MESSAGE, "order.paid", TypeSource.LITERAL), new ProcessCodeUse(WORKER,
                "fail", ProcessCodeUse.Kind.THROWS_ERROR, "REVIEW_FAILED", TypeSource.LITERAL), new ProcessCodeUse(
                WORKER, "other", ProcessCodeUse.Kind.PUBLISHES_MESSAGE, "order.other", TypeSource.LITERAL)),
            List.of()), new ArrayList<>());
        assertThat(withCode.codeOf(model, paid)).extracting(ProcessCodeUse::method).containsExactly("pay");
        assertThat(withCode.codeOf(model, failed)).extracting(ProcessCodeUse::method).containsExactly("fail");
        assertThat(withCode.codeOf(model, review)).isEmpty();
    }

    @Test
    @DisplayName("a workspace binds steps to performers of other applications")
    void shouldBindAcrossApplications() {
        final Process order = new Process("order", "Order", true, List.of(task("ship", "order.ship")), List.of());
        final ProcessFacts own = ProcessAssembly.assemble("orders", List.of(model(OWN, "order.bpmn", order)),
            new ProcessCode(List.of(), List.of(deploys("order.bpmn")), List.of(), List.of()), new ArrayList<>());
        final ProcessBinding.Applied shipping = new ProcessBinding.Applied("shipping", List.of(), new ProcessCode(
            List.of(performer("order.ship")), List.of(), List.of(), List.of()));

        final ProcessAssembly.Rebound rebound = ProcessAssembly.rebind("orders", own, List.of(
            new ProcessBinding.Applied("orders", own.entries(), own.code()), shipping));

        assertThat(rebound.facts().bindings()).singleElement().satisfies(binding ->
            assertThat(binding.application()).isEqualTo("shipping"));
        assertThat(rebound.findings()).isEmpty();
    }

    @Test
    @DisplayName("a call of a process another application holds raises no finding and names the holder")
    void shouldCallProcessesOfOtherApplications() {
        final Process order = new Process("order", "Order", true, List.of(ProcessElement.of("pay", "Pay",
            ElementKind.CALL_ACTIVITY).withDetails("payment", null, List.of(), List.of()), ProcessElement.of(
                "refund", "Refund", ElementKind.CALL_ACTIVITY).withDetails("refund", null, List.of(), List.of())),
            List.of());
        final ProcessFacts orders = ProcessAssembly.assemble("orders", List.of(model(OWN, "order.bpmn", order)),
            new ProcessCode(List.of(), List.of(deploys("order.bpmn")), List.of(), List.of()), new ArrayList<>());
        final Process payment = new Process("payment", "Payment", true, List.of(), List.of());
        final ProcessFacts billing = ProcessAssembly.assemble("billing", List.of(model(new ProcessModel.Origin(
            "billing", null), "payment.bpmn", payment)), new ProcessCode(List.of(), List.of(deploys("payment.bpmn")),
                List.of(), List.of()), new ArrayList<>());
        final Map<String, ProcessFacts> all = new LinkedHashMap<>();
        all.put("orders", orders);
        all.put("empty", ProcessFacts.NONE);
        all.put("billing", billing);

        final Map<String, ProcessAssembly.Rebound> rebound = ProcessAssembly.acrossWorkspace(all);

        assertThat(rebound).containsOnlyKeys("orders", "billing");
        final ProcessAssembly.Rebound again = rebound.get("orders");
        assertThat(again.findings()).extracting(Finding::category, finding -> finding.arguments().get(2))
            .containsExactly(tuple(FindingCategory.CALLED_PROCESS_MISSING, "refund"));
        assertThat(again.facts().called()).containsExactly(new ProcessFacts.CalledProcess("payment", "billing",
            "payment"));
        assertThat(again.facts().holder("payment")).contains(new ProcessFacts.CalledProcess("payment", "billing",
            "payment"));
        assertThat(again.facts().holder("order")).contains(new ProcessFacts.CalledProcess("order", null, "order"));
        assertThat(again.facts().holder("refund")).isEmpty();
        assertThat(rebound.get("billing").facts().called()).isEmpty();
    }

    @Test
    @DisplayName("names broken into lines by the modeller become one line")
    void shouldPutNamesOnOneLine() {
        assertThat(ProcessElement.of("mail", "Send\n  Welcome-Mail ", ElementKind.SERVICE_TASK).name())
            .isEqualTo("Send Welcome-Mail");
        assertThat(new Process("p", " \t", true, List.of(), List.of()).name()).isNull();
    }

    @Test
    @DisplayName("resource names and patterns match the paths of models")
    void shouldMatchResources() {
        assertThat(ResourcePattern.matches("classpath*:/bpmn/**/*.bpmn", "bpmn/a/b.bpmn")).isTrue();
        assertThat(ResourcePattern.matches("classpath:bpmn/*.bpmn", "bpmn/a.bpmn")).isTrue();
        assertThat(ResourcePattern.matches("classpath:bpmn/*.bpmn", "bpmn/a/b.bpmn")).isFalse();
        assertThat(ResourcePattern.matches("order", "processes/order.bpmn")).isTrue();
        assertThat(ResourcePattern.matches("processes/order.bpmn", "processes/order.bpmn")).isTrue();
        assertThat(ResourcePattern.matches("other/order.bpmn", "processes/order.bpmn")).isFalse();
        assertThat(ResourcePattern.matches("file:/x/*.bpmn20.xml", "x/a.bpmn20.xml")).isTrue();
        assertThat(ResourcePattern.matches(" ", "a.bpmn")).isFalse();
    }

    @Test
    @DisplayName("the parts of a model check their identifiers")
    void shouldValidateParts() {
        assertThatThrownBy(() -> ProcessElement.of(" ", null, ElementKind.TASK))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Process("p", null, true, List.of(task("a", null), task("a", null)), List.of()))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Work.Companion("x", " ")).isInstanceOf(IllegalArgumentException.class);
        assertThat(new ProcessMessage("Message_1x", "Message_1x", null).placeholder()).isTrue();
        assertThat(new ProcessMessage("m", "Message_36dkcng", null).placeholder()).isTrue();
        assertThat(new ProcessMessage("m", "Message_PaymentReceived", null).placeholder()).isFalse();
        assertThat(new ProcessError("e", null, null).label()).isEqualTo("e");
        assertThat(new Participant("p", null, null).external()).isTrue();
        assertThat(ElementKind.CALL_ACTIVITY.work()).isTrue();
        assertThat(ElementKind.BOUNDARY_EVENT.event()).isTrue();
        assertThat(ElementKind.SERVICE_TASK.label()).isEqualTo("service-task");
        assertThat(new Timer(Timer.Kind.DURATION, " PT5M ").expression()).isEqualTo("PT5M");
        assertThat(model(OWN, "a\\b.bpmn").fileName()).isEqualTo("b.bpmn");
        assertThat(ProcessFacts.NONE.empty()).isTrue();
    }
}
