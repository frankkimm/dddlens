package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.analysis.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalysisResult;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeApplicationCommand;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.context.PartitionAssignment;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.ModuleCut;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Maven modules cut by subject as parts, on the example {@code shop-modules}: catalog and billing as one module each,
 * shipping as an aggregating module of one module per layer, and a shared module.
 */
@DisplayName("Maven modules cut by subject as parts")
class ModulePartsAcceptanceTest {

    private static final String EXAMPLE = "shop-modules";

    @Test
    @DisplayName("tell the cut by subject with the aggregating module and report no subject as undetermined")
    void shouldTellTheCutBySubject() {
        final ArchitectureModel model = Examples.buildModules(EXAMPLE).model();
        final ModuleCut cut = model.modules().cut();

        assertThat(cut.sliced()).isTrue();
        assertThat(cut.subjects()).extracting(ModuleCut.Unit::name, ModuleCut.Unit::aggregating).containsExactly(
            tuple("shop-billing", false), tuple("shop-catalog", false), tuple("shop-shipping", true));
        assertThat(cut.subjects().getLast().modules()).containsExactly("shipping-adapter", "shipping-application",
            "shipping-domain");
        assertThat(cut.shared()).extracting(ModuleCut.Unit::name).containsExactly("shop-shared");
        assertThat(model.findings()).filteredOn(finding -> finding.category()
            == FindingCategory.MODULE_LAYER_UNDETERMINED).extracting(finding -> finding.arguments().getFirst())
            .doesNotContain("shop-billing", "shop-catalog");
    }

    @Test
    @DisplayName("propose one part per subject and a shared kernel, written into the configuration with modules")
    void shouldProposeThePartsFromTheModules() throws IOException {
        final Path output = Examples.output("analysis-partitions/shop-modules");
        final Path config = output.resolve("dddlens.yaml");
        Files.deleteIfExists(config);

        final AnalysisResult result = new DddlensRunner().analyzeApplication().execute(new AnalyzeApplicationCommand(
            new AnalysisInput(Examples.moduleClasses(EXAMPLE), Examples.classpath()).withApplication(EXAMPLE,
                "1.0.0"), config, output.resolve("analysis"), AnalysisOptions.DEFAULT));

        assertThat(Files.readString(config, StandardCharsets.UTF_8)).contains("partitionKind: bounded-context",
            "  - name: billing\n    modules: [shop-billing]", "  - name: shared\n    kind: shared-kernel\n"
                + "    modules: [shop-shared]",
            "  - name: shipping\n    modules: [shipping-adapter, shipping-application, shipping-domain]");
        assertThat(Files.readString(result.report(), StandardCharsets.UTF_8)).contains(
            "| shipping | `shipping-adapter`, `shipping-application`, `shipping-domain` | aggregating module "
                + "shop-shipping with 3 modules with domain, application, adapters, name without layer |",
            "| shared (shared kernel) |");
        GoldenFiles.assertMatches(output, "analysis-partitions/shop-modules", Set.of("dddlens.yaml",
            "analysis-report.md", "analysis.json"));
    }

    @Test
    @DisplayName("assign the types by their modules, derive the use between the parts and report the unused relation")
    void shouldAssignThePartsByModule() throws IOException {
        Examples.runModulesNamed(EXAMPLE, "dddlens-parts.yaml", "module-parts", EXAMPLE);
        final ArchitectureModel model = Examples.buildModules(EXAMPLE, "dddlens-parts.yaml").model();

        assertThat(List.of("billing.application.CreateInvoiceService", "shared.domain.Money",
            "shipping.domain.Shipment", "shipping.application.ShipOrder"))
            .extracting(name -> model.partitioning().assignments().byType().get(TypeRef.of("com.example.shop."
                + name))).extracting(PartitionAssignment::partition, PartitionAssignment::basis,
                    PartitionAssignment::via).containsExactly(
                        tuple("billing", PartitionAssignment.Basis.MODULE, "shop-billing"),
                        tuple("shared", PartitionAssignment.Basis.MODULE, "shop-shared"),
                        tuple("shipping", PartitionAssignment.Basis.MODULE, "shipping-domain"),
                        tuple("shipping", PartitionAssignment.Basis.MODULE, "shipping-application"));
        assertThat(model.partitioning().relations()).extracting(relation -> relation.downstream() + " -> "
            + relation.upstream()).contains("billing -> catalog");
        assertThat(model.findings()).extracting(Finding::category).contains(FindingCategory.PARTITION_RELATION_UNUSED)
            .doesNotContain(FindingCategory.PARTITION_MISSING);
        final String report = Files.readString(Examples.output("module-parts").resolve("report.md"),
            StandardCharsets.UTF_8);
        assertThat(report).contains("### Cut by subject", "| shop-shipping | subject | shipping-adapter, "
            + "shipping-application, shipping-domain |", "| shop-shared | shared | shop-shared |");
    }
}
