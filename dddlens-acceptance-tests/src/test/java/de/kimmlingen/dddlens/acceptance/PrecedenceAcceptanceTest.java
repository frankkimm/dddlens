package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.finding.Severity;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Sources, precedence, strict mode and the heuristic switch on an example with deliberate problems.
 */
@DisplayName("Precedence and traceability")
class PrecedenceAcceptanceTest {

    private static final String EXAMPLE = "order-conflicts";

    @Test
    @DisplayName("names the source of every role, lets code win and reports conflicts, orphans and gaps as warnings")
    void shouldReportSourcesAndConflicts() throws IOException {
        final GenerationResult result = Examples.run(EXAMPLE, "conflicts", false);

        assertThat(result.successful()).isTrue();
        assertThat(result.findings()).extracting(Finding::severity, Finding::category).containsExactlyInAnyOrder(
            tuple(Severity.WARNING, FindingCategory.CONFLICT_CODE_YAML),
            tuple(Severity.WARNING, FindingCategory.ORPHAN_CONFIG_ENTRY),
            tuple(Severity.WARNING, FindingCategory.UNASSIGNED_IN_SCOPE),
            tuple(Severity.WARNING, FindingCategory.UNASSIGNED_IN_SCOPE),
            tuple(Severity.INFO, FindingCategory.USE_CASE_CHAIN_OPEN));
        final String report = Files.readString(result.report());
        assertThat(report)
            .contains("| `com.example.order.domain.OrderLine` | ENTITY |  | CODE_MARKER_DLC Entity | VALUE_OBJECT (YAML_CLASS")
            .contains("| `com.example.order.domain.Order` | AGGREGATE_ROOT |  | JMOLECULES AggregateRoot |")
            .contains("| `com.example.order.domain.OrderId` | IDENTITY |  | JMOLECULES Identifier |")
            .contains("| `com.example.order.application.PlaceOrderUseCase` | APPLICATION_SERVICE | PRIMARY_PORT |");
        GoldenFiles.assertMatches(Examples.output("conflicts"), "order-conflicts", Set.of(".md"));
    }

    @Test
    @DisplayName("strict mode turns the warnings into errors and still writes the report")
    void shouldFailInStrictMode() {
        final GenerationResult result = Examples.run(EXAMPLE, "conflicts-strict", true);

        assertThat(result.successful()).isFalse();
        assertThat(result.errorCount()).isEqualTo(4);
        assertThat(result.report()).exists();
    }

    @Test
    @DisplayName("the switched-on heuristic gives the handler the role of its use case, with the heuristic as source")
    void shouldInheritRoleWithHeuristic() throws IOException {
        final GenerationResult result = Examples.run(EXAMPLE, "dddlens-heuristic.yaml", "conflicts-heuristic", false);

        assertThat(result.findings()).filteredOn(finding -> finding.category() == FindingCategory.UNASSIGNED_IN_SCOPE)
            .singleElement().satisfies(finding -> assertThat(finding.message()).contains("Coupon"));
        assertThat(Files.readString(result.report())).contains(
            "| `com.example.order.application.PlaceOrderHandler` | APPLICATION_SERVICE |  | HEURISTIC "
                + "inheritRoleToSubtypes via PlaceOrderUseCase |");
    }
}
