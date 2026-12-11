package de.kimmlingen.dddlens.adapter.out.render.analysis;

import de.kimmlingen.dddlens.application.analysis.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.analysis.model.AnalysisOutcome;
import de.kimmlingen.dddlens.application.rolemodel.model.Provenance;
import de.kimmlingen.dddlens.domain.analysis.AdapterStructure;
import de.kimmlingen.dddlens.domain.analysis.AnalysisStatus;
import de.kimmlingen.dddlens.domain.analysis.ClassProposal;
import de.kimmlingen.dddlens.domain.analysis.ComparedRoles;
import de.kimmlingen.dddlens.domain.analysis.ComparisonResult;
import de.kimmlingen.dddlens.domain.analysis.Confidence;
import de.kimmlingen.dddlens.domain.analysis.ConfigurationProposal;
import de.kimmlingen.dddlens.domain.analysis.DetailDeviation;
import de.kimmlingen.dddlens.domain.analysis.Evidence;
import de.kimmlingen.dddlens.domain.analysis.EvidenceKind;
import de.kimmlingen.dddlens.domain.analysis.IgnoreProposal;
import de.kimmlingen.dddlens.domain.analysis.PartitionProposal;
import de.kimmlingen.dddlens.domain.analysis.ProfileAssessment;
import de.kimmlingen.dddlens.domain.analysis.ProfileCharacteristic;
import de.kimmlingen.dddlens.domain.analysis.RoleDeviation;
import de.kimmlingen.dddlens.domain.analysis.RuleProposal;
import de.kimmlingen.dddlens.domain.analysis.StructureProposal;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AnalysisReportAdapter")
class AnalysisReportAdapterTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");
    private static final TypeRef MONEY = TypeRef.of("com.example.domain.Money");
    private static final TypeRef ADDRESS = TypeRef.of("com.example.domain.Address");
    private static final TypeRef OPEN = TypeRef.of("com.example.domain.Open");

    private final AnalysisReportAdapter adapter = new AnalysisReportAdapter();

    @Test
    @DisplayName("writes all sections in a fixed order")
    void shouldWriteSectionsInOrder() {
        final String report = adapter.report(outcome(comparison(), null, "en")).content();

        assertThat(report).startsWith("# Analysis of shop\n");
        assertThat(sections(report)).containsExactly("Summary", "Profiles", "Rules", "Single assignments",
            "Scope and adapters", "Partitioning", "Open", "Deviations", "Next steps");
        assertThat(report).contains("No bounded contexts proposed: none");
    }

    @Test
    @DisplayName("lists the proposed bounded contexts with their reason, or why there are none")
    void shouldListProposedBoundedContexts() {
        final AnalysisOutcome base = outcome(null, null, "de");
        final AnalysisOutcome proposed = new AnalysisOutcome(base.proposal().withPartitions(List.of(
            new PartitionProposal("lending", "lending..", "own layer packages: application, model"),
            new PartitionProposal("catalogue", "catalogue..", "own layer packages: domain")), null), null, null,
            "../dddlens.yaml", null, false, new Provenance("shop", "1.0", "0.1.0"),
            new AnalysisOptions(null, null, "de"));

        assertThat(adapter.report(proposed).content()).contains("## Gliederung",
            "| catalogue | `catalogue..` | own layer packages: domain |",
            "| lending | `lending..` | own layer packages: application, model |");
        final AnalysisOutcome none = new AnalysisOutcome(base.proposal().withPartitions(List.of(),
            "cut by layers first"), null, null, "../dddlens.yaml", null, false, new Provenance("shop", "1.0",
                "0.1.0"), new AnalysisOptions(null, null, "de"));
        assertThat(adapter.report(none).content()).contains("Keine Bounded Contexts vorgeschlagen: cut by layers "
            + "first");
    }

    @Test
    @DisplayName("sums the types: proposal, code and open types make the types in scope")
    void shouldSumTypes() {
        final String report = adapter.report(outcome(null, null, "en")).content();

        assertThat(report).contains("| Types in scope | 6 |", "| with a role from the proposal | 4 |",
            "| with a role from the code | 1 |", "| without a role (open) | 1 |", "| Status | complete |",
            "| Profile | hexagonal (determined) |", "| Application | shop 1.0 |", "| dddlens | 0.1.0 |",
            "| Files written | `../dddlens.yaml`, `analysis-report.md`, `analysis.json` |");
        assertThat(report).doesNotContain("## Deviations");
    }

    @Test
    @DisplayName("lists profiles, rules and single assignments as tables with confidence and evidence")
    void shouldListRulesWithEvidence() {
        final String report = adapter.report(outcome(null, null, "en")).content();

        assertThat(report).contains("| hexagonal | 0.90 | 0.90 | aggregate (mandatory, fulfilled): 1 type<br>"
            + "events (not fulfilled) |");
        assertThat(report).contains("Reason: Best score, at least 0.60 and 0.05 ahead of the next profile.");
        assertThat(report).contains("| `values` | `domain.. record` | VALUE_OBJECT | 0 | 2: Address, Money | low"
            + " (uncertain) | TYPE_KIND record; PACKAGE domain.. |");
        assertThat(report).contains("| `com.example.domain.Order` | AGGREGATE_ROOT | `identity: orderId` | high |"
            + " SIGNATURE loaded and saved (Repository) |");
        assertThat(report).contains("- Scope: `domain..`, `application..`", "| `..mapper..` | 4 | low (uncertain)"
            + " | no type with a role |", "`in.package: adapter.in..`");
        assertThat(report).contains("- `com.example.domain.Open`", "- WARNING DDDLENS-");
    }

    @Test
    @DisplayName("shows agreement, deviations with their sources and deviations in details")
    void shouldShowDeviations() {
        final String report = adapter.report(outcome(comparison(), null, "en")).content();

        assertThat(report).contains("Agreement with the existing configuration: 75.0 % (3 of 4 types).");
        assertThat(report).contains("| `com.example.domain.Address` | ENTITY (classes) | VALUE_OBJECT (rule values) |");
        assertThat(report).contains("| `com.example.domain.Order` | identity |  | orderId |");
    }

    @Test
    @DisplayName("names why there is no comparison and suggests reading use cases without writing ones")
    void shouldNameMissingComparison() {
        final String report = adapter.report(outcome(null, "invalid: version 2", "en")).content();

        assertThat(report).contains("No comparison with the existing configuration: invalid: version 2");
        assertThat(report).contains("diagrams.allUseCases: true");
    }

    @Test
    @DisplayName("writes the report in German")
    void shouldWriteGerman() {
        final Document report = adapter.report(outcome(comparison(), null, "de"));

        assertThat(report.fileName()).isEqualTo("analysis-report.md");
        assertThat(report.content()).startsWith("# Analyse von shop\n").contains("## Zusammenfassung",
            "| Status | vollständig |", "## Abweichungen", "Übereinstimmung mit der vorhandenen Konfiguration: 75.0 %",
            "low (unsicher)");
    }

    private static List<String> sections(final String report) {
        return report.lines().filter(line -> line.startsWith("## ")).map(line -> line.substring(3)).toList();
    }

    static AnalysisOutcome outcome(final ComparisonResult comparison, final String problem, final String language) {
        final RuleProposal values = new RuleProposal("values", "domain..", TypeKind.RECORD, null, null,
            List.of(Role.VALUE_OBJECT), false, 0, new TreeSet<>(List.of(MONEY, ADDRESS)), List.of(
                Evidence.of(EvidenceKind.PACKAGE, "domain.."), Evidence.of(EvidenceKind.TYPE_KIND, "record")),
            Confidence.LOW, null);
        final ClassProposal order = new ClassProposal(ORDER, TypeKind.CLASS, List.of(Role.AGGREGATE_ROOT),
            RoleDetails.none().withIdentityField("orderId"), List.of(new Evidence(EvidenceKind.SIGNATURE,
                "loaded and saved", "Repository")), Confidence.HIGH, null);
        final ProfileAssessment hexagonal = new ProfileAssessment("hexagonal", 0.9, List.of(
            new ProfileCharacteristic("aggregate", true, true, "1 type"),
            new ProfileCharacteristic("events", false, false, null)));
        final ConfigurationProposal proposal = new ConfigurationProposal("com.example", "hexagonal", false,
            List.of(hexagonal, new ProfileAssessment("layered", 0.1, null)), new StructureProposal(
                List.of("domain..", "application.."), List.of(new IgnoreProposal("..mapper..", 4,
                    "no type with a role")), true, new AdapterStructure(null, "adapter.in..", null, null, null)),
            List.of(values), List.of(order), new TreeSet<>(List.of(OPEN)), 1, 6, List.of(Finding.of(
                FindingCategory.UNASSIGNED_IN_SCOPE, OPEN, OPEN.qualifiedName())), AnalysisStatus.COMPLETE);
        return new AnalysisOutcome(proposal, comparison, problem, comparison == null && problem == null
            ? "../dddlens.yaml" : null, comparison == null && problem == null ? null : "dddlens.proposed.yaml",
            false, new Provenance("shop", "1.0", "0.1.0"), new AnalysisOptions(null, null, language));
    }

    static ComparisonResult comparison() {
        return new ComparisonResult(4, 3, List.of(new RoleDeviation(ADDRESS, ComparedRoles.of(List.of(Role.ENTITY),
            "classes"), ComparedRoles.of(List.of(Role.VALUE_OBJECT), "rule values"))), List.of(new DetailDeviation(
                ORDER, "identity", null, "orderId")));
    }
}
