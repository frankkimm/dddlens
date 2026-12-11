package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.analysis.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalysisResult;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeApplicationCommand;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.module.ModuleDependency;
import de.kimmlingen.dddlens.domain.module.ModuleFacts;
import de.kimmlingen.dddlens.domain.module.ModuleInfo;
import de.kimmlingen.dddlens.domain.module.ModuleLayer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Maven modules as facts on the examples cut by layer: the modules with their layer from the roles of their types,
 * the dependencies from the POMs and the findings of the check of their direction.
 */
@DisplayName("Maven modules")
class ModulesAcceptanceTest {

    @Test
    @DisplayName("tell the layer of every module of an example cut cleanly by layer and find nothing")
    void shouldTellTheLayersOfACleanCut() {
        final var result = Examples.buildModules("order-modules");
        final ModuleFacts modules = result.model().modules();

        assertThat(modules.modules()).extracting(ModuleInfo::name, ModuleInfo::layer).containsExactly(
            tuple("order-adapter-persistence", ModuleLayer.OUTBOUND_ADAPTER),
            tuple("order-adapter-web", ModuleLayer.INBOUND_ADAPTER),
            tuple("order-application", ModuleLayer.APPLICATION),
            tuple("order-boot", ModuleLayer.CONFIGURATION),
            tuple("order-domain", ModuleLayer.DOMAIN));
        assertThat(modules.dependencies()).extracting(ModuleDependency::from, ModuleDependency::to,
            ModuleDependency::assessment).containsExactly(
                tuple("order-adapter-persistence", "order-application", ModuleDependency.Assessment.OK),
                tuple("order-adapter-web", "order-application", ModuleDependency.Assessment.OK),
                tuple("order-application", "order-domain", ModuleDependency.Assessment.OK),
                tuple("order-boot", "order-adapter-persistence", ModuleDependency.Assessment.OK),
                tuple("order-boot", "order-adapter-web", ModuleDependency.Assessment.OK));
        assertThat(modules.violations()).isEmpty();
        assertThat(result.model().findings()).extracting(Finding::category).doesNotContain(
            FindingCategory.MODULE_DEPENDENCY_OUTWARD, FindingCategory.ADAPTER_MODULES_COUPLED,
            FindingCategory.FRAMEWORK_IN_DOMAIN_MODULE);
    }

    @Test
    @DisplayName("find exactly the three violations of the direction in the example with violations")
    void shouldFindTheThreeViolations() {
        final var result = Examples.buildModules("order-modules-violations");

        assertThat(result.model().findings()).filteredOn(finding -> finding.category().code().compareTo(
            "DDDLENS-126") >= 0 && finding.category().code().compareTo("DDDLENS-128") <= 0)
            .extracting(finding -> finding.category().code() + " " + String.join(" ", finding.arguments()))
            .containsExactlyInAnyOrder(
                "DDDLENS-126 order-domain order-adapter-mail",
                "DDDLENS-127 order-adapter-persistence order-adapter-web",
                "DDDLENS-128 order-domain org.springframework:spring-context (FRAMEWORK)");
    }

    @Test
    @DisplayName("draw the modules, list them in the report and export them")
    void shouldWriteDiagramReportAndExport() throws IOException {
        Examples.runModules("order-modules-violations", "modules-violations", false);
        final Path output = Examples.output("modules-violations");

        final String diagram = Files.readString(output.resolve("modules/modules.nomnoml"), StandardCharsets.UTF_8);
        assertThat(diagram).contains("[<AF> Domain <<Layer>>|", "order-domain", "DDDLENS-126", "DDDLENS-127");
        final String report = Files.readString(output.resolve("report.md"), StandardCharsets.UTF_8);
        assertThat(report).contains("## Modules", "| order-domain | Domain |", "**order-adapter-mail** (DDDLENS-126)");
        final String export = Files.readString(output.resolve("model.json"), StandardCharsets.UTF_8);
        assertThat(export).contains("\"modules\": {", "\"assessment\": \"OUTWARD\"");
    }

    @Test
    @DisplayName("use the modules as signs in the analysis")
    void shouldUseTheModulesAsSigns() throws IOException {
        final Path output = Examples.output("analysis/order-modules");
        Files.deleteIfExists(output.resolve("dddlens.yaml"));

        final AnalysisResult result = new DddlensRunner().analyzeApplication().execute(new AnalyzeApplicationCommand(
            new AnalysisInput(Examples.moduleClasses("order-modules"), Examples.classpath())
                .withApplication("order-modules", "1.0.0"), output.resolve("dddlens.yaml"), output.resolve("analysis"),
            AnalysisOptions.DEFAULT));

        final String report = Files.readString(result.report(), StandardCharsets.UTF_8);
        assertThat(report).contains("MODULE_LIBRARY no framework, used by all modules", "MODULE_NAME order-domain");
    }

    @Test
    @DisplayName("leave a single module without module facts")
    void shouldLeaveASingleModuleAlone() {
        assertThat(Examples.buildModel("order-spring").model().modules().modules()).isEqualTo(List.of());
    }
}
