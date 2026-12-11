package de.kimmlingen.dddlens.adapter.out.render.diff;

import de.kimmlingen.dddlens.application.comparison.model.ApplicationDiff;
import de.kimmlingen.dddlens.application.comparison.model.DiffOutput;
import de.kimmlingen.dddlens.application.comparison.model.WorkspaceDiff;
import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import de.kimmlingen.dddlens.domain.diff.ModelDiff;
import de.kimmlingen.dddlens.domain.diff.ModelDiffService;
import de.kimmlingen.dddlens.domain.diff.SystemDiff;
import de.kimmlingen.dddlens.domain.diff.SystemDiffService;
import de.kimmlingen.dddlens.domain.export.ExportedApplication;
import de.kimmlingen.dddlens.domain.export.ExportedEdges;
import de.kimmlingen.dddlens.domain.export.ExportedEdges.Inbound;
import de.kimmlingen.dddlens.domain.export.ExportedEdges.Interface;
import de.kimmlingen.dddlens.domain.export.ExportedFinding;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedOperation;
import de.kimmlingen.dddlens.domain.export.ExportedRelation;
import de.kimmlingen.dddlens.domain.export.ExportedRole;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.ContextLink;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.InterfaceLink;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.Participant;
import de.kimmlingen.dddlens.domain.export.ExportedType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("DiffReportAdapter")
class DiffReportAdapterTest {

    private static final String BASE = "com.example.shop";

    private static final DiffOutput ENGLISH = new DiffOutput(null, false, "en", DiffOutput.DEFAULT_MAX_LENGTH);

    private final DiffReportAdapter adapter = new DiffReportAdapter();

    private final ModelDiffService service = new ModelDiffService();

    private static ExportedType type(final String name, final String role, final String sourceKind,
            final String module) {
        return new ExportedType(BASE + "." + name, "CLASS", role == null ? List.of()
            : List.of(new ExportedRole("DDD", role, sourceKind, "rule", 0, new TreeMap<>(), List.of())), "Domain", "d",
            module);
    }

    private static ExportedModel model(final String label, final String basePackage, final List<ExportedType> types,
            final List<ExportedRelation> relations, final List<ExportedFinding> findings, final ExportedEdges edges,
            final String generator) {
        return new ExportedModel(label, 1, generator, "en", new ExportedApplication(basePackage, "1.0.0", null, null,
            null, false), types, relations, findings, edges);
    }

    private ModelDiff everyGroup() {
        final ExportedModel before = model("main", BASE, List.of(type("domain.Order", "ENTITY", "YAML_RULE", "shop"),
            type("domain.Draft", "ENTITY", "YAML_RULE", "shop"), type("domain.Price", "VALUE_OBJECT", "YAML_RULE",
                "shop"), type("domain.Line", "ENTITY", "YAML_RULE", "shop"),
            type("domain.Item", "ENTITY", "YAML_RULE", "shop")),
            List.of(new ExportedRelation(BASE + ".domain.Order", BASE + ".domain.Draft", "CONTAINS", "draft", "ONE")),
            List.of(), new ExportedEdges(null, null, null, null, null), "0.1.0");
        final ExportedModel after = model("feature/x", BASE, List.of(type("domain.Order", "AGGREGATE_ROOT",
            "YAML_RULE", "shop"), type("domain.Voucher", "VALUE_OBJECT", "YAML_RULE", "shop"),
            type("domain.pricing.Price", "VALUE_OBJECT", "YAML_RULE", "shop"),
            type("domain.Line", "ENTITY", "YAML_CLASS", "shop"), type("domain.Item", "ENTITY", "YAML_RULE", "core")),
            List.of(new ExportedRelation(BASE + ".domain.Order", BASE + ".domain.Voucher", "CONTAINS", "a|b", "ONE")),
            List.of(new ExportedFinding(ExportedFinding.UNASSIGNED, "DDDLENS-103", "WARNING", BASE + ".domain.Clock",
                "no role")),
            new ExportedEdges(List.of(new Inbound(BASE + ".adapter.in.ShopController", List.of(new Interface(
                BASE + ".api.ShopApi", List.of(new ExportedOperation("place", "POST", "/orders")))), List.of())),
                null, null, null, null), "0.1.0");
        return service.compare(before, after);
    }

    @Test
    @DisplayName("writes head, summary and all groups in fixed order with names relative to the base package")
    void shouldWriteAllSectionsInOrder() {
        final String report = adapter.render(everyGroup(), ENGLISH, Map.of()).content();

        assertThat(report).startsWith("## Architecture diff: com.example.shop\n\n| | from | to |\n|---|---|---|\n"
            + "| State | `main` | `feature/x` |\n| Version | 1.0.0 | 1.0.0 |\n| dddlens | 0.1.0 | 0.1.0 |\n\n");
        assertThat(positions(report, "### Summary", "### Types", "### Assignment", "### Placement", "### Relations",
            "### Edges of the application", "### Findings")).isSorted();
        assertThat(report)
            .contains("| Types added | 1 |", "| Types removed | 1 |", "| Types moved | 1 |", "| Roles changed | 1 |",
                "| Relations added / removed | 1 / 1 |", "| Inbound adapters added / removed | 1 / 0 |",
                "| Operations added / removed | 1 / 0 |", "| Findings new / resolved | 1 / 0 |")
            .doesNotContain("| Outbound ports added")
            .contains("| `domain.Order` | role changed | ENTITY | AGGREGATE_ROOT |")
            .contains("| `domain.pricing.Price` | moved | `domain.Price` | VALUE_OBJECT |")
            .contains("| `domain.Line` | YAML_RULE rule | YAML_CLASS rule |")
            .contains("| `domain.Item` | Domain, shop | Domain, core |")
            .contains("| added | `domain.Order` | `domain.Voucher` | CONTAINS | a\\|b |")
            .contains("| added | operation | `place (POST /orders)` | `api.ShopApi` |")
            .contains("| new | DDDLENS-103 | WARNING | UNASSIGNED_IN_SCOPE | `domain.Clock` |")
            .doesNotContain("<details>").doesNotContain("\r").endsWith("|\n");
    }

    @Test
    @DisplayName("consists of head and the sentence for no change if nothing changed")
    void shouldSayNoChange() {
        final ExportedModel model = model("main", BASE, List.of(type("domain.Order", "ENTITY", "YAML_RULE", "shop")),
            List.of(), List.of(), null, "0.1.0");

        final String report = adapter.render(service.compare(model, model), ENGLISH, Map.of()).content();

        assertThat(report).endsWith("| dddlens | 0.1.0 | 0.1.0 |\n\nNo architectural change.\n")
            .doesNotContain("###");
    }

    @Test
    @DisplayName("collapses a table from 16 rows and shortens the longest table above the maximum length")
    void shouldCollapseAndShorten() {
        final List<ExportedType> many = new ArrayList<>();
        for (int index = 0; index < 40; index++) {
            many.add(type("domain.Type" + (100 + index), "ENTITY", "YAML_RULE", "shop"));
        }
        final ModelDiff diff = service.compare(model("a", BASE, List.of(), List.of(), List.of(), null, "0.1.0"),
            model("b", BASE, many, List.of(), List.of(), null, "0.1.0"));

        final String full = adapter.render(diff, new DiffOutput(null, false, "en", 0), Map.of()).content();
        final String shortened = adapter.render(diff, new DiffOutput(null, false, "en", 1500), Map.of()).content();

        assertThat(full).contains("<details><summary>Types (40)</summary>", "</details>", "`domain.Type139`")
            .doesNotContain("more, see architecture-diff.json");
        assertThat(shortened.length()).isLessThanOrEqualTo(1500);
        assertThat(shortened).contains("<details><summary>Types (40)</summary>").containsPattern(
            "… and \\d+ more, see architecture-diff\\.json").doesNotContain("`domain.Type139`");
    }

    @Test
    @DisplayName("names groups that are not comparable, a different application and the failed conditions")
    void shouldNameNotComparableGroupsWarningAndConditions() {
        final ExportedModel old = model("old", BASE, List.of(new ExportedType(BASE + ".A", "CLASS", List.of(), null,
            null, null)), List.of(), List.of(), null, null);
        final ExportedModel other = model("new", "org.other", List.of(type("domain.Order", "ENTITY", "YAML_RULE",
            "shop")), List.of(), List.of(), null, "0.1.0");
        final Map<DiffCondition, Integer> failed = new LinkedHashMap<>();
        failed.put(DiffCondition.REMOVED_TYPE, 1);
        failed.put(DiffCondition.ANY, 2);

        final String report = adapter.render(service.compare(old, other), ENGLISH, failed).content();

        assertThat(report).contains("> Warning: the two exports belong to different applications (com.example.shop, "
            + "org.other).")
            .contains("Edges: not comparable (the export of \"from\" has no adapters section).")
            .contains("Placement: not comparable (the export of \"from\" records no layers and modules).")
            .endsWith("Failed conditions: removed-type (1), any (2).\n");
    }

    @Test
    @DisplayName("writes German headings and texts and keeps roles and codes")
    void shouldWriteGerman() {
        final String report = adapter.render(everyGroup(), new DiffOutput(null, false, "de", 0),
            Map.of(DiffCondition.NEW_UNASSIGNED, 1)).content();

        assertThat(report).startsWith("## Architektur-Diff: com.example.shop\n\n| | von | nach |")
            .contains("### Zusammenfassung", "| Typen hinzugekommen | 1 |", "### Ränder der Anwendung",
                "| `domain.Order` | Rolle geändert | ENTITY | AGGREGATE_ROOT |", "| neu | DDDLENS-103 | WARNING |")
            .endsWith("Verletzte Bedingungen: new-unassigned (1).\n");
    }

    @Test
    @DisplayName("writes a workspace with the table of applications, the system and one section per changed application")
    void shouldWriteWorkspace() {
        final ExportedSystem before = new ExportedSystem("a", 1, List.of(new Participant("order", "application",
            "analysed")), List.of(), List.of());
        final ExportedSystem after = new ExportedSystem("b", 1, List.of(new Participant("order", "application",
            "analysed"), new Participant("payment", "application", "analysed")), List.of(new InterfaceLink("order",
                "payment", "com.example.payment.PaymentApi", "com.example.shop.PaymentClient", "derived")),
            List.of(new ContextLink("order", "payment", "anticorruption-layer", "suggested")));
        final SystemDiff system = new SystemDiffService().compare(before, after);
        final ModelDiff same = service.compare(model("a", BASE, List.of(), List.of(), List.of(), null, "0.1.0"),
            model("b", BASE, List.of(), List.of(), List.of(), null, "0.1.0"));
        final WorkspaceDiff diff = new WorkspaceDiff("shop-system", "a1b2c3d", WorkspaceDiff.WORKING_COPY, List.of(
            new ApplicationDiff("order", ApplicationDiff.State.COMPARED, null, everyGroup()),
            new ApplicationDiff("billing", ApplicationDiff.State.COMPARED, null, same),
            new ApplicationDiff("payment", ApplicationDiff.State.ADDED, null, null),
            new ApplicationDiff("legacy", ApplicationDiff.State.NOT_COMPARABLE, ApplicationDiff.MISSING_IN_TO, null)),
            system, null, null, null, null, null);

        final String report = adapter.render(diff, ENGLISH, Map.of()).content();

        assertThat(report).startsWith("# Architecture diff: workspace shop-system\n\n`a1b2c3d` → `working copy`\n\n"
            + "| Application | Result |\n|---|---|\n| order | 12 changes |\n| billing | no change |\n| payment | added |\n"
            + "| legacy | not comparable (no model export in \"to\") |\n\n## System\n\n### Systems\n");
        assertThat(report).contains("| payment | added | – | application, analysed |",
            "| added | order | payment | `com.example.payment.PaymentApi` | `com.example.shop.PaymentClient` |",
            "| order | payment | – | anticorruption-layer (suggested) |", "## order\n\n### Summary")
            .doesNotContain("## billing");

        final String skipped = adapter.render(new WorkspaceDiff("w", "a", "b", List.of(new ApplicationDiff("billing",
            ApplicationDiff.State.COMPARED, null, same)), null, WorkspaceDiff.SKIPPED_SELECTION, null, null, null,
            null), new DiffOutput(null, false, "de", 0), Map.of()).content();
        assertThat(skipped).contains("Systemüberblick: nicht verglichen, nur ausgewählte Anwendungen.",
            "Keine Änderung der Architektur.", "| billing | keine Änderung |");
    }

    private static List<Integer> positions(final String text, final String... parts) {
        final List<Integer> result = new ArrayList<>();
        for (final String part : parts) {
            assertThat(text).contains(part);
            result.add(text.indexOf(part));
        }
        return result;
    }
}
