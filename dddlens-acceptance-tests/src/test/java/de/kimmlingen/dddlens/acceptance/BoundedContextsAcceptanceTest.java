package de.kimmlingen.dddlens.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import de.kimmlingen.dddlens.bootstrap.DddlensRequest;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.finding.Severity;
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
 * Divides an application whose aggregates lie in one package into declared parts: assignment through the aggregates,
 * findings, relationships between the parts, report and export.
 */
@DisplayName("Parts of an application")
class BoundedContextsAcceptanceTest {

    private static final Set<String> OUTPUTS = Set.of(".md", ".json");

    private static final String SHOP = "com.example.shop.";

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    @DisplayName("assigns every type through the named aggregates and matches the golden files of report and export")
    void shouldAssignThroughAggregates() throws IOException {
        final GenerationResult result = Examples.run("shop-contexts", "contexts", false);

        assertThat(result.successful()).isTrue();
        assertThat(result.findings()).extracting(Finding::category).doesNotContain(
            FindingCategory.PARTITION_MISSING, FindingCategory.PARTITION_AMBIGUOUS);
        final JsonNode export = mapper.readTree(Files.readString(Examples.output("contexts").resolve("model.json"),
            StandardCharsets.UTF_8));
        assertThat(export.get("partitionKind").asText()).isEqualTo("bounded-context");
        assertThat(export.get("types")).extracting(type -> type.get("name").asText().replace(SHOP, ""),
            type -> type.at("/partition/name").asText()).contains(
                tuple("domain.Order", "Ordering"), tuple("domain.OrderLine", "Ordering"),
                tuple("domain.OrderId", "Ordering"), tuple("application.port.out.OrderRepository", "Ordering"),
                tuple("application.OrderService", "Ordering"), tuple("application.PlaceOrderCommand", "Ordering"),
                tuple("domain.Invoice", "Billing"), tuple("domain.InvoiceId", "Billing"),
                tuple("application.InvoiceService", "Billing"), tuple("application.CreateInvoiceCommand", "Billing"),
                tuple("application.port.out.PaymentPort", "Billing"), tuple("domain.common.Money", "Shared"));
        assertThat(export.get("partitions")).extracting(partition -> partition.get("name").asText())
            .containsExactly("Ordering", "Billing", "Shared");
        assertThat(export.at("/partitions/1/relations")).extracting(relation -> relation.get("upstream").asText(),
            relation -> relation.get("kind").asText()).contains(tuple("Ordering", "CUSTOMER_SUPPLIER"),
                tuple("Shared", "SHARED_KERNEL"));
        GoldenFiles.assertMatches(Examples.output("contexts"), "contexts/shop", OUTPUTS);
    }

    @Test
    @DisplayName("reports types without part and types of several parts, strictly as errors")
    void shouldReportMissingAndAmbiguousParts() throws IOException {
        final Path example = Examples.classes("shop-contexts").getParent().getParent();
        final String configuration = Files.readString(example.resolve("dddlens.yaml"), StandardCharsets.UTF_8);
        final Path withoutBilling = write("contexts-missing.yaml", configuration.replace("""
              - name: Billing
                description: Invoices and their payment
                aggregates: [domain.Invoice]
                classes: [application.port.out.PaymentPort]
            """, "").replace("contextRelations:\n  - { from: Billing, to: Ordering, kind: customer-supplier }\n",
            "").replace("conventions:\n  diagramDefaults: false\n", "")
            + "conventions:\n  partitionDerivation: false   # the types of Billing shall stay without part\n");
        final Path withoutShared = write("contexts-ambiguous.yaml", configuration.replace("""
              - name: Shared
                kind: shared-kernel
                packages: [domain.common..]
            """, ""));

        final GenerationResult missing = run(withoutBilling, "contexts-missing", false);
        final GenerationResult strict = run(withoutBilling, "contexts-strict", true);
        final GenerationResult ambiguous = run(withoutShared, "contexts-ambiguous", false);

        assertThat(missing.findings()).filteredOn(finding -> finding.category() == FindingCategory.PARTITION_MISSING)
            .extracting(finding -> finding.type().simpleName())
            .contains("Invoice", "InvoiceService", "PaymentPort");
        assertThat(strict.successful()).isFalse();
        assertThat(strict.findings()).filteredOn(finding -> finding.category() == FindingCategory.PARTITION_MISSING)
            .allMatch(finding -> finding.severity() == Severity.ERROR);
        assertThat(ambiguous.findings()).filteredOn(finding -> finding.category()
            == FindingCategory.PARTITION_AMBIGUOUS).extracting(finding -> finding.type().simpleName())
            .containsExactly("Money");
    }

    @Test
    @DisplayName("leaves report and export of an application without declaration as they were")
    void shouldKeepOutputsWithoutDeclaration() throws IOException {
        Examples.run("order-yaml", "contexts-none", false);

        GoldenFiles.assertMatches(Examples.output("contexts-none"), "model-export/order-yaml", Set.of(".json"));
        assertThat(Files.readString(Examples.output("contexts-none").resolve("report.md"), StandardCharsets.UTF_8))
            .doesNotContain("Bounded context").doesNotContain("Area");
    }

    @Test
    @DisplayName("draws one domain diagram per part and shows the abbreviation of the part with origin all")
    void shouldDrawDiagramPerPartAndOrigin() throws IOException {
        final Path example = Examples.classes("shop-contexts").getParent().getParent();
        final Path all = write("contexts-origin.yaml", Files.readString(example.resolve("dddlens.yaml"),
            StandardCharsets.UTF_8).replace("display:\n  origin: layer", "display:\n  origin: all"));

        final GenerationResult result = run(all, "contexts-origin", false);

        assertThat(result.successful()).isTrue();
        final Path domain = Examples.output("contexts-origin").resolve("domain");
        assertThat(domain.resolve("context-Ordering.nomnoml")).exists();
        assertThat(domain.resolve("context-Billing.nomnoml")).exists();
        assertThat(domain.resolve("context-Shared.nomnoml")).as("the shared kernel gets no diagram")
            .doesNotExist();
        final String billing = Files.readString(domain.resolve("context-Billing.nomnoml"), StandardCharsets.UTF_8);
        assertThat(billing).contains("⟦d:sc:bil⟧ Invoice", "⟦d:sc:sha⟧ Money", "[<LGS> Bounded contexts |", "sha — Shared")
            .doesNotContain("⟧ Order <<");
        GoldenFiles.assertMatches(domain, "contexts/shop-origin", Set.of(".nomnoml", ".puml"));
    }

    private static Path write(final String name, final String content) throws IOException {
        final Path file = Examples.output(name).getParent().resolve(name);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private static GenerationResult run(final Path config, final String output, final boolean strict) {
        return new DddlensRunner().run(new DddlensRequest(config, List.of(Examples.classes("shop-contexts")),
            Examples.classpath(), Examples.output(output), strict));
    }
}
