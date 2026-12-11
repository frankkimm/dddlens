package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.comparison.model.ApplicationDiff;
import de.kimmlingen.dddlens.application.comparison.model.WorkspaceDiff;
import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import de.kimmlingen.dddlens.domain.diff.ModelDiff;
import de.kimmlingen.dddlens.domain.diff.ModelDiffService;
import de.kimmlingen.dddlens.domain.diff.SystemDiff;
import de.kimmlingen.dddlens.domain.diff.SystemDiffService;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.output.Document;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExportReaderAdapterTest.resource;
import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("DiffExportAdapter")
class DiffExportAdapterTest {

    private final DiffExportAdapter adapter = new DiffExportAdapter();

    private final ObjectMapper mapper = new ObjectMapper();

    private static ModelDiff diff() {
        final ModelExportReaderAdapter reader = new ModelExportReaderAdapter();
        final ExportedModel before = reader.read(resource("without-placement.json"), "main");
        final ExportedModel after = reader.read(resource("unknown-fields.json"), "feature");
        return new ModelDiffService().compare(before, after);
    }

    @Test
    @DisplayName("writes the fields of the contract, the failed conditions and no finding messages")
    void shouldWriteContractFields() throws IOException {
        final Document document = adapter.export(diff(), Map.of(DiffCondition.ROLE_CHANGED, 1));

        assertThat(document.fileName()).isEqualTo("architecture-diff.json");
        assertThat(document.content()).endsWith("}\n").doesNotContain("\r").doesNotContain("\"message\"");
        final JsonNode json = mapper.readTree(document.content());
        assertThat(json.get("formatVersion").asInt()).isOne();
        assertThat(json.get("kind").asText()).isEqualTo("application");
        assertThat(json.at("/from/label").asText()).isEqualTo("main");
        assertThat(json.at("/to/revision").asText()).isEqualTo("a1b2c3d");
        assertThat(json.get("sameApplication").asBoolean()).isTrue();
        assertThat(json.at("/summary/rolesChanged").asInt()).isOne();
        assertThat(json.get("types")).singleElement().satisfies(type -> {
            assertThat(type.get("kinds").get(0).asText()).isEqualTo("ROLE_CHANGED");
            assertThat(type.at("/after/roles/0").asText()).isEqualTo("SAGA");
            assertThat(type.get("type").asText()).startsWith("com.example.shop.");
        });
        assertThat(json.at("/edges/state").asText()).isEqualTo("compared");
        assertThat(json.at("/placement/state").asText()).isEqualTo("not-comparable");
        assertThat(json.at("/placement/missingIn/0").asText()).isEqualTo("from");
        assertThat(json.get("failedConditions")).extracting(JsonNode::asText).containsExactly("role-changed");
    }

    @Test
    @DisplayName("writes the same document for the same comparison")
    void shouldBeDeterministic() {
        assertThat(adapter.export(diff(), Map.of()).content()).isEqualTo(adapter.export(diff(), Map.of()).content());
    }

    @Test
    @DisplayName("writes a workspace with applications in every state and the system overview")
    void shouldWriteWorkspace() throws IOException {
        final ModelExportReaderAdapter reader = new ModelExportReaderAdapter();
        final SystemExportReaderAdapter systems = new SystemExportReaderAdapter();
        final SystemDiff system = new SystemDiffService().compare(systems.read(resource("system-before.json"), "a"),
            systems.read(resource("system-current.json"), "b"));
        final ExportedModel model = reader.read(resource("current.json"), "a");
        final WorkspaceDiff workspace = new WorkspaceDiff("shop-system", "a1b2c3d", WorkspaceDiff.WORKING_COPY,
            List.of(new ApplicationDiff("order", ApplicationDiff.State.COMPARED, null,
                new ModelDiffService().compare(model, model)),
                new ApplicationDiff("billing", ApplicationDiff.State.ADDED, null, null),
                new ApplicationDiff("legacy", ApplicationDiff.State.NOT_COMPARABLE, ApplicationDiff.MISSING_IN_FROM,
                    null)), system, null, null, null, null, null);

        final JsonNode json = mapper.readTree(adapter.export(workspace, Map.of(DiffCondition.ANY, 4)).content());

        assertThat(json.get("kind").asText()).isEqualTo("workspace");
        assertThat(json.get("to").asText()).isEqualTo("working copy");
        assertThat(json.get("applications")).extracting(node -> node.get("state").asText())
            .containsExactly("compared", "added", "not-comparable");
        assertThat(json.at("/applications/0/diff/summary/typesAdded").asInt()).isZero();
        assertThat(json.at("/applications/2/reason").asText()).isEqualTo("missing-in-from");
        assertThat(json.at("/system/participants/0/change").asText()).isEqualTo("added");
        assertThat(json.at("/system/interfaceRelations/0/change").asText()).isEqualTo("added");
        assertThat(json.at("/system/contextRelations")).extracting(node -> node.get("change").asText())
            .containsExactlyInAnyOrder("changed", "added");
        assertThat(json.get("systemSkippedReason").isNull()).isTrue();

        final WorkspaceDiff skipped = new WorkspaceDiff("w", "a", "b", List.of(), null, WorkspaceDiff.SKIPPED_SELECTION,
            null, null, null, null);
        final JsonNode withoutSystem = mapper.readTree(adapter.export(skipped, Map.of()).content());
        assertThat(withoutSystem.get("system").isNull()).isTrue();
        assertThat(withoutSystem.get("systemSkippedReason").asText()).isEqualTo("selection");
    }
}
