package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.java.adaptermodel.systemfixture.ProcessFixtures;
import de.kimmlingen.dddlens.adapter.out.java.processpattern.ProcessPatterns;
import de.kimmlingen.dddlens.application.rolemodel.model.ProcessesConfig;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.process.ProcessCode;
import de.kimmlingen.dddlens.domain.process.ProcessCode.Performer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessCodeUse;
import de.kimmlingen.dddlens.domain.process.ProcessCode.TypeSource;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Process code of the Java technologies")
class ProcessCodeTest {

    private static CodeTypes code;

    private static JavaTechnologies technologies;

    @BeforeAll
    static void open() {
        code = SystemFixtureTypes.open();
        technologies = new JavaTechnologies(JavaTechnologies.shipped(), code, new CallSiteCache(code), "", List.of());
    }

    @AfterAll
    static void close() {
        code.close();
    }

    private static String simple(final Class<?> type) {
        return type.getName();
    }

    private static List<String> performers(final ProcessCode found) {
        return found.performers().stream().map(performer -> performer.type().qualifiedName()
            .substring(performer.type().qualifiedName().lastIndexOf('$') + 1) + "." + performer.method() + " "
            + performer.workType().value() + " " + performer.workType().source()).toList();
    }

    @Test
    @DisplayName("reads workers by annotation, by registration over implementations and helpers, and open registrations")
    void shouldReadPerformers() {
        final ProcessCode found = technologies.processes();

        assertThat(performers(found)).contains("AnnotatedWorkers.ship order.ship LITERAL",
            "AnnotatedWorkers.bill bill METHOD", "AnnotatedWorkers.pack ${orders.pack-type} CONFIGURATION",
            "ReserveUseCase.handledJobType order.reserve METHOD", "CancelUseCase.handledJobType order.cancel METHOD", "Receiver.listen order.task-created LITERAL",
            "Receiver.listen order.task-completed LITERAL");
        assertThat(found.openPerformers()).singleElement().satisfies(open -> {
            assertThat(open.type().qualifiedName()).isEqualTo(simple(ProcessFixtures.Receiver.class));
            assertThat(open.method()).isEqualTo("dynamic");
        });
    }

    @Test
    @DisplayName("reads deployments, messages, started processes, errors and variables")
    void shouldReadUses() {
        final ProcessCode found = technologies.processes();

        assertThat(found.deployments()).extracting(deployment -> deployment.resources().getFirst())
            .containsExactlyInAnyOrder("classpath*:/processes/**/*.bpmn", "processes/order.bpmn");
        assertThat(found.uses()).extracting(use -> use.kind() + " " + use.value()).contains(
            "PUBLISHES_MESSAGE order.paid", "STARTS_PROCESS order-fulfilment", "THROWS_ERROR SHIPPING_FAILED",
            "THROWS_ERROR STOCK_MISSING",
            "WRITES_VARIABLE orderId");
        assertThat(found.uses(ProcessCodeUse.Kind.STARTS_PROCESS)).singleElement().satisfies(use ->
            assertThat(use.method()).isEqualTo("start"));
    }

    @Test
    @DisplayName("applies the patterns of the configuration to implementations and keys")
    void shouldApplyPatterns() {
        final ProcessesConfig config = new ProcessesConfig(true, List.of(
            new ProcessesConfig.WorkerPattern(simple(ProcessFixtures.StepUseCase.class), "handledJobType",
                "flows.{key}.type", "", "", ProcessesConfig.WorkerPattern.Kind.STEP),
            new ProcessesConfig.WorkerPattern("", "", "flows.jumps.*.type", "jump", "com.example.Setup",
                ProcessesConfig.WorkerPattern.Kind.JUMP),
            new ProcessesConfig.WorkerPattern("", "", "flows.none.*", "", "com.example.Setup", null)),
            List.of(new ProcessesConfig.DeploymentPattern("flows.models.*.file", false),
                new ProcessesConfig.DeploymentPattern("flows.unknown.*", true)), List.of());
        final Map<String, ConfigurationValue> settings = Map.of(
            "flows.order.reserve.type", new ConfigurationValue("flows.order.reserve.type", Map.of("", "reserve-v2")),
            "flows.jumps.back.type", new ConfigurationValue("flows.jumps.back.type", Map.of("", "jump-back")),
            "flows.models.order.file", new ConfigurationValue("flows.models.order.file", Map.of("", "order")));

        final ProcessCode found = ProcessPatterns.read(config, technologies.code(), settings);

        assertThat(performers(found)).containsExactlyInAnyOrder("ReserveUseCase. reserve-v2 PATTERN",
            "com.example.Setup.jump jump-back PATTERN");
        assertThat(found.performers()).filteredOn(performer -> performer.kind() == Performer.Kind.JUMP).hasSize(1);
        assertThat(found.openPerformers()).singleElement().satisfies(open ->
            assertThat(open.reason()).contains("flows.order.cancel.type"));
        assertThat(found.deployments()).singleElement().satisfies(deployment -> {
            assertThat(deployment.resources()).containsExactly("order");
            assertThat(deployment.source()).isEqualTo(TypeSource.PATTERN);
        });
        assertThat(found.unusedPatterns()).containsExactly("deployments: flows.unknown.*", "workers: flows.none.*");
    }
}
