package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.io.IOException;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AnalysisExportAdapter")
class AnalysisExportAdapterTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");
    private static final TypeRef MONEY = TypeRef.of("com.example.domain.Money");
    private static final TypeRef ADDRESS = TypeRef.of("com.example.domain.Address");

    private final AnalysisExportAdapter adapter = new AnalysisExportAdapter();

    @Test
    @DisplayName("writes the fields of the contract with sorted lists and relative paths")
    void shouldWriteContractFields() throws IOException {
        final Document export = adapter.export(outcome(null));
        final JsonNode json = new ObjectMapper().readTree(export.content());

        assertThat(export.fileName()).isEqualTo("analysis.json");
        assertThat(json.get("formatVersion").asInt()).isEqualTo(1);
        assertThat(json.get("generator").get("version").asText()).isEqualTo("0.1.0");
        assertThat(json.get("application").get("name").asText()).isEqualTo("shop");
        assertThat(json.get("status").asText()).isEqualTo("complete");
        assertThat(json.get("profile").get("selected").asText()).isEqualTo("hexagonal");
        assertThat(json.get("profile").get("forced").asBoolean()).isFalse();
        assertThat(json.get("profiles").get(0).get("characteristics").get(0).get("fulfilled").asBoolean()).isTrue();
        assertThat(json.get("structure").get("scopePackages").toString()).isEqualTo("[\"domain..\",\"application..\"]");
        assertThat(json.get("structure").get("ignorePackages").get(0).get("confidence").asText()).isEqualTo("low");
        assertThat(json.get("structure").get("adapters").get("inPackage").asText()).isEqualTo("adapter.in..");
        final JsonNode rule = json.get("rules").get(0);
        assertThat(rule.get("id").asText()).isEqualTo("values");
        assertThat(rule.get("kind").asText()).isEqualTo("record");
        assertThat(rule.get("roles").toString()).isEqualTo("[\"VALUE_OBJECT\"]");
        assertThat(rule.get("matches").toString()).isEqualTo(
            "[\"com.example.domain.Address\",\"com.example.domain.Money\"]");
        assertThat(rule.get("evidence").get(0).get("kind").asText()).isEqualTo("TYPE_KIND");
        final JsonNode single = json.get("classes").get(0);
        assertThat(single.get("class").asText()).isEqualTo("com.example.domain.Order");
        assertThat(single.get("details").get("identity").asText()).isEqualTo("orderId");
        assertThat(single.get("evidence").get(0).get("detail").asText()).isEqualTo("Repository");
        assertThat(json.get("open").toString()).isEqualTo("[]");
        assertThat(json.get("findings").get(0).get("code").asText()).startsWith("DDDLENS-");
        assertThat(json.get("files").get("configuration").asText()).isEqualTo("../dddlens.yaml");
        assertThat(json.get("files").get("proposal").isNull()).isTrue();
        assertThat(json.get("comparison").isNull()).isTrue();
        assertThat(export.content()).endsWith("}\n");
    }

    @Test
    @DisplayName("writes numbers with at most three decimals")
    void shouldRoundNumbers() throws IOException {
        final JsonNode json = new ObjectMapper().readTree(adapter.export(outcome(null)).content());

        assertThat(json.get("profiles").get(0).get("score").toString()).isEqualTo("0.667");
        assertThat(json.get("profiles").get(1).get("score").toString()).isEqualTo("0");
    }

    @Test
    @DisplayName("writes the proposed bounded contexts with their reason only when there are some")
    void shouldWritePartitions() throws IOException {
        final AnalysisOutcome plain = outcome(null);
        assertThat(new ObjectMapper().readTree(adapter.export(plain).content()).has("partitions")).isFalse();

        final AnalysisOutcome proposed = new AnalysisOutcome(plain.proposal().withPartitions(List.of(
            new de.kimmlingen.dddlens.domain.analysis.PartitionProposal("lending", "lending..", "own layer packages: "
                + "model")), null), null, null, "../dddlens.yaml", null, true, new Provenance("shop", "1.0", "0.1.0"),
            plain.options());
        final JsonNode partitions = new ObjectMapper().readTree(adapter.export(proposed).content()).get("partitions");

        assertThat(partitions.toString()).isEqualTo("[{\"name\":\"lending\",\"pattern\":\"lending..\","
            + "\"reason\":\"own layer packages: model\"}]");
    }

    @Test
    @DisplayName("writes the comparison with deviations and deviations in details")
    void shouldWriteComparison() throws IOException {
        final ComparisonResult comparison = new ComparisonResult(4, 3, List.of(new RoleDeviation(ADDRESS,
            ComparedRoles.of(List.of(Role.ENTITY), "classes"), ComparedRoles.ignored("rule"))), List.of(
                new DetailDeviation(ORDER, "identity", null, "orderId")));

        final JsonNode json = new ObjectMapper().readTree(adapter.export(outcome(comparison)).content())
            .get("comparison");

        assertThat(json.get("population").asInt()).isEqualTo(4);
        assertThat(json.get("agreement").toString()).isEqualTo("0.75");
        final JsonNode deviation = json.get("deviations").get(0);
        assertThat(deviation.get("type").asText()).isEqualTo("com.example.domain.Address");
        assertThat(deviation.get("existing").get("roles").toString()).isEqualTo("[\"ENTITY\"]");
        assertThat(deviation.get("proposed").get("state").asText()).isEqualTo("ignored");
        assertThat(json.get("detailDeviations").get(0).get("proposed").asText()).isEqualTo("orderId");
    }

    private static AnalysisOutcome outcome(final ComparisonResult comparison) {
        final RuleProposal values = new RuleProposal("values", "domain..", TypeKind.RECORD, null, null,
            List.of(Role.VALUE_OBJECT), false, 0, new TreeSet<>(List.of(MONEY, ADDRESS)), List.of(
                Evidence.of(EvidenceKind.PACKAGE, "domain.."), Evidence.of(EvidenceKind.TYPE_KIND, "record")),
            Confidence.LOW, null);
        final ClassProposal order = new ClassProposal(ORDER, TypeKind.CLASS, List.of(Role.AGGREGATE_ROOT),
            RoleDetails.none().withIdentityField("orderId").withAggregate(ORDER), List.of(new Evidence(
                EvidenceKind.SIGNATURE, "loaded and saved", "Repository")), Confidence.HIGH, null);
        final ConfigurationProposal proposal = new ConfigurationProposal("com.example", "hexagonal", false,
            List.of(new ProfileAssessment("hexagonal", 2.0 / 3, List.of(new ProfileCharacteristic("aggregate", true,
                true, "1 type"))), new ProfileAssessment("layered", 0, null)), new StructureProposal(
                    List.of("domain..", "application.."), List.of(new IgnoreProposal("..mapper..", 4, "none")), true,
                    new AdapterStructure(null, "adapter.in..", null, null, null)), List.of(values), List.of(order),
            null, 0, 3, List.of(Finding.of(FindingCategory.UNASSIGNED_IN_SCOPE, MONEY, MONEY.qualifiedName())),
            AnalysisStatus.COMPLETE);
        return new AnalysisOutcome(proposal, comparison, null, comparison == null ? "../dddlens.yaml" : null,
            comparison == null ? null : "dddlens.proposed.yaml", true, new Provenance("shop", "1.0", "0.1.0"),
            AnalysisOptions.DEFAULT);
    }
}
