package de.kimmlingen.dddlens.application.process;

import de.kimmlingen.dddlens.application.process.port.out.ProcessModelPort;
import de.kimmlingen.dddlens.application.process.service.ProcessAnalysisService;
import de.kimmlingen.dddlens.application.process.service.ProcessCodeSettings;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.ProcessModelSource;
import de.kimmlingen.dddlens.application.rolemodel.model.ProcessesConfig;
import de.kimmlingen.dddlens.application.rolemodel.model.Provenance;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.process.ElementKind;
import de.kimmlingen.dddlens.domain.process.Process;
import de.kimmlingen.dddlens.domain.process.ProcessCode;
import de.kimmlingen.dddlens.domain.process.ProcessCode.NamedValue;
import de.kimmlingen.dddlens.domain.process.ProcessCode.Performer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.TypeSource;
import de.kimmlingen.dddlens.domain.process.ProcessElement;
import de.kimmlingen.dddlens.domain.process.ProcessModel;
import de.kimmlingen.dddlens.domain.process.Work;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Process analysis")
class ProcessAnalysisServiceTest {

    private static final TypeRef WORKER = TypeRef.of("com.example.flow.ShipWorker");

    private final List<List<ProcessModelSource>> asked = new ArrayList<>();

    private ProcessModelPort port(final ProcessModelPort.ModelsRead read) {
        return (application, entries, further) -> {
            asked.add(further);
            return read;
        };
    }

    private static ArchitectureModel model(final ProcessCode code) {
        return new ArchitectureModel(new TreeMap<>(), new TreeMap<>(), null, null, null)
            .withAdapters(new AdapterModel(null, null, null, null, null, null, null).withProcessCode(code));
    }

    private static DddlensConfiguration configuration(final boolean enabled) {
        return new DddlensConfiguration(1, "com.example", null, null, null, null, null, null, null, null)
            .withProcesses(new ProcessesConfig(enabled, null, null, null));
    }

    private static AnalysisInput input() {
        return new AnalysisInput(List.of(Path.of("classes")), List.of(), new Provenance("orders", "1", null))
            .withProcessSources(List.of(new ProcessModelSource("models", Path.of("models"))));
    }

    private static ProcessModel order() {
        final ProcessElement ship = ProcessElement.of("ship", "Ship", ElementKind.SERVICE_TASK)
            .withWork(new Work("order.ship", false, null, List.of(), null));
        return new ProcessModel(new ProcessModel.Origin("orders", null), "order.bpmn", List.of(new Process("order",
            "Order", true, List.of(ship), List.of())), null, null, null, null, true, null, "");
    }

    @Test
    @DisplayName("adds the processes, binds the steps and reports unreadable models and unused patterns")
    void shouldAddProcesses() {
        final ProcessAnalysisService service = new ProcessAnalysisService(port(new ProcessModelPort.ModelsRead(
            List.of(order()), List.of(new ProcessModelPort.Unreadable("broken.bpmn", "not well-formed")))));
        final ProcessCode code = new ProcessCode(List.of(new Performer(WORKER, "ship", new NamedValue("order.ship",
            TypeSource.LITERAL), Performer.Kind.STEP)), List.of(), List.of(), List.of(), List.of("workers: a.*"));

        final ArchitectureModel result = service.analyse(model(code), configuration(true), input(), false);

        assertThat(asked).singleElement().satisfies(further -> assertThat(further).hasSize(1));
        assertThat(result.processes().bindings("order", "ship")).hasSize(1);
        assertThat(result.findings()).extracting(Finding::category).contains(
            FindingCategory.PROCESS_MODEL_UNREADABLE, FindingCategory.PROCESS_PATTERN_UNUSED);
        assertThat(result.findings()).filteredOn(finding -> finding.category()
            == FindingCategory.PROCESS_PATTERN_UNUSED).singleElement().satisfies(finding ->
                assertThat(finding.arguments()).containsExactly("a.*", "workers"));
    }

    @Test
    @DisplayName("without models and process code, or switched off, the model stays as it is")
    void shouldKeepModelWithoutProcesses() {
        final ArchitectureModel model = model(ProcessCode.NONE);
        final ProcessAnalysisService service = new ProcessAnalysisService(port(ProcessModelPort.ModelsRead.NONE));

        assertThat(service.analyse(model, configuration(true), input(), false)).isSameAs(model);
        assertThat(service.analyse(model, configuration(false), input(), false)).isSameAs(model);
        assertThat(asked).hasSize(1);
    }

    @Test
    @DisplayName("puts the values of the configuration into placeholders of the process code")
    void shouldResolveSettings() {
        final ProcessCode code = new ProcessCode(List.of(new Performer(WORKER, "pack", new NamedValue(
            "${orders.pack-type:pack}", TypeSource.CONFIGURATION), null), new Performer(WORKER, "lost",
                new NamedValue("${orders.lost}", TypeSource.CONFIGURATION), null)), List.of(new ProcessCode
                    .ProcessDeployment(WORKER, List.of("${orders.model}"), List.of(), null)), List.of(new ProcessCode
                        .ProcessCodeUse(WORKER, "send", ProcessCode.ProcessCodeUse.Kind.PUBLISHES_MESSAGE,
                            "${orders.message}", TypeSource.CONFIGURATION)), List.of());

        assertThat(ProcessCodeSettings.needsSettings(code)).isTrue();
        final ProcessCode resolved = ProcessCodeSettings.resolve(code, Map.of(
            "orders.pack-type", new ConfigurationValue("orders.pack-type", Map.of("", "pack-v2", "test", "pack-t")),
            "orders.model", new ConfigurationValue("orders.model", Map.of("", "order.bpmn")),
            "orders.message", new ConfigurationValue("orders.message", Map.of("", "order.paid"))));

        assertThat(resolved.performers()).extracting(performer -> performer.workType().value())
            .containsExactlyInAnyOrder("pack-v2", "pack-t");
        assertThat(resolved.openPerformers()).singleElement().satisfies(open ->
            assertThat(open.reason()).contains("orders.lost"));
        assertThat(resolved.deployments().getFirst().resources()).containsExactly("order.bpmn");
        assertThat(resolved.uses().getFirst().value()).isEqualTo("order.paid");
        assertThat(ProcessCodeSettings.needsSettings(resolved)).isFalse();
    }
}
