package de.kimmlingen.dddlens.adapter.in.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import de.kimmlingen.dddlens.application.exploration.model.view.ApplicationCard;
import de.kimmlingen.dddlens.application.exploration.model.view.DeploymentView;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.port.in.ReadSourceFileUseCase;
import de.kimmlingen.dddlens.application.recording.model.DeploymentAssignmentResult;
import de.kimmlingen.dddlens.application.recording.model.PrefixResult;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.api.PrefixMapping;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static java.util.Map.entry;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The interface against its contract {@code src/main/openapi/dddlens-ui-api.yaml}: every operation has exactly one
 * route and every route an operation, and every schema has exactly the fields of the record the server sends.
 */
@DisplayName("Contract of the web UI")
class ContractTest {

    private static final Map<String, Class<? extends Record>> SCHEMAS = Map.ofEntries(
        entry("ElementRef", ElementRef.class), entry("ApplicationCard", ApplicationCard.class),
        entry("Metrics", ApplicationCard.Metrics.class), entry("Finding", ApplicationCard.Finding.class),
        entry("FileLink", ApplicationCard.FileLink.class), entry("StatusView", View.Status.class),
        entry("SystemView", View.System.class), entry("ExternalRow", View.ExternalRow.class),
        entry("RelationRow", View.RelationRow.class), entry("SystemFindingRow", View.SystemFindingRow.class),
        entry("ApplicationView", View.Application.class),
        entry("PartRow", View.PartRow.class), entry("ModuleRow", View.ModuleRow.class),
        entry("UseCaseRow", View.UseCaseRow.class), entry("InterfaceRow", View.InterfaceRow.class),
        entry("TableRow", View.TableRow.class), entry("TypesView", View.Types.class),
        entry("TypeRow", View.TypeRow.class), entry("PartView", View.Part.class), entry("Node", View.Node.class),
        entry("Edge", View.Edge.class), entry("PartUse", View.PartUse.class), entry("UseCaseView", View.UseCase.class),
        entry("Column", View.Column.class), entry("Box", View.Box.class), entry("OpenEnd", View.OpenEnd.class),
        entry("Continuation", View.Continuation.class), entry("TypeView", View.Type.class),
        entry("RoleRow", View.RoleRow.class), entry("Occurrence", View.Occurrence.class),
        entry("RelationOfType", View.RelationOfType.class), entry("SourceInfo", View.SourceInfo.class),
        entry("ReachView", View.Reach.class), entry("ReachRow", View.ReachRow.class),
        entry("InterfaceView", View.Interface.class), entry("Operation", View.Operation.class),
        entry("SearchView", View.Search.class), entry("Source", ReadSourceFileUseCase.Source.class),
        entry("OpenRequest", CommandController.OpenRequest.class), entry("FrontendView", View.Frontend.class),
        entry("RouteRow", View.RouteRow.class), entry("OperationRow", View.OperationRow.class),
        entry("FrontendFinding", View.FrontendFinding.class), entry("CallRow", View.CallRow.class),
        entry("RouteView", View.Route.class), entry("OperationView", View.OperationDetail.class),
        entry("SpecificationView", View.Specification.class),
        entry("FrontendElementView", View.FrontendElement.class),
        entry("SpecificationRow", View.SpecificationRow.class),
        entry("PrefixMapping", PrefixMapping.class), entry("PrefixResult", PrefixResult.class),
        entry("PrefixRequest", CommandController.PrefixRequest.class),
        entry("DeploymentView", DeploymentView.Overview.class),
        entry("EnvironmentColumn", DeploymentView.EnvironmentColumn.class),
        entry("MatrixRow", DeploymentView.MatrixRow.class), entry("MatrixCell", DeploymentView.MatrixCell.class),
        entry("DefinitionRow", DeploymentView.DefinitionRow.class),
        entry("CatalogRow", DeploymentView.CatalogRow.class), entry("CatalogLink", DeploymentView.CatalogLink.class),
        entry("DeploymentFinding", DeploymentView.FindingRow.class),
        entry("SourceLink", DeploymentView.SourceLink.class), entry("DeploymentTreeView", DeploymentView.Tree.class),
        entry("TreeCard", DeploymentView.TreeCard.class), entry("TreeFrame", DeploymentView.TreeFrame.class),
        entry("TreeRow", DeploymentView.TreeRow.class), entry("TreeEdge", DeploymentView.TreeEdge.class),
        entry("DeploymentResourceView", DeploymentView.ResourceDetail.class),
        entry("ResourceFact", DeploymentView.Fact.class), entry("DeploymentIconsView", DeploymentView.Icons.class),
        entry("ResourceIcon", DeploymentView.Icon.class),
        entry("PropertiesView", DeploymentView.Properties.class), entry("PropertyRow", DeploymentView.PropertyRow.class),
        entry("PropertyCell", DeploymentView.PropertyCell.class), entry("ReachabilityView",
            DeploymentView.Reachability.class), entry("AccessRow", DeploymentView.AccessRow.class),
        entry("MeshView", DeploymentView.Mesh.class), entry("MeshRow", DeploymentView.MeshRow.class),
        entry("EnvironmentComparisonView", DeploymentView.Comparison.class),
        entry("EnvironmentDifferenceRow", DeploymentView.DifferenceRow.class),
        entry("DeploymentSourceView", DeploymentView.SourceFile.class),
        entry("SourceOpenRequest", CommandController.SourceOpenRequest.class),
        entry("DeploymentAssignmentRequest", CommandController.DeploymentAssignmentRequest.class),
        entry("DeploymentAssignmentResult", DeploymentAssignmentResult.class),
        entry("RunSystem", FullRuns.SystemStep.class));

    private static JsonNode contract;

    @BeforeAll
    static void readContract() throws IOException {
        contract = new ObjectMapper(new YAMLFactory()).readTree(Path.of("src/main/openapi/dddlens-ui-api.yaml")
            .toFile());
    }

    @Test
    @DisplayName("has exactly one route for every operation of the contract")
    void shouldMatchTheRoutes() {
        final List<String> operations = new ArrayList<>();
        contract.path("paths").properties().forEach(path -> path.getValue().properties().forEach(method ->
            operations.add(method.getKey().toUpperCase(java.util.Locale.ROOT) + " " + path.getKey())));
        final DddlensRunner runner = new DddlensRunner();
        try (UiServer server = new UiServer("127.0.0.1", 0, new UiUseCases(runner.loadView(),
            runner.openWorkspace(), runner.readSourceFile(), runner.loadFixOptions(), runner.previewCorrection(),
            runner.correctAssignment(), runner.quickRun(), runner.loadAnalysis(), runner.startAnalysis(),
            runner.loadConfiguration(), runner.previewRuleChange(), runner.changeRules(),
            runner.runWorkspace(), runner.recordState(), runner.loadSettings(), runner.changeSettings(),
            runner.loadPendingChanges(), runner.discardChanges(), runner.commitChanges(), runner.loadHistory(),
            runner.loadComparison(), runner.loadCodeChanges(), runner.loadCodeDiff(), runner.inspectSources(), runner.testBuildCommand(), runner.saveWorkspace(), runner.generateConfiguration(),
            runner.loadAccessOptions(), runner.previewAccess(), runner.setAccess()))) {
            final List<String> routes = server.routes().stream()
                // a parameter that may hold slashes, <id> in the server, is {id} in the contract
                .map(route -> route.replace("/*", "/{path}").replace("<", "{").replace(">", "}")).toList();

            assertThat(new TreeSet<>(routes)).containsExactlyElementsOf(new TreeSet<>(operations));
            assertThat(routes).doesNotHaveDuplicates();
        }
    }

    @Test
    @DisplayName("describes every view with exactly the fields of its record")
    void shouldMatchTheSchemas() {
        final JsonNode schemas = contract.path("components").path("schemas");
        for (final Map.Entry<String, Class<? extends Record>> mapping : SCHEMAS.entrySet()) {
            final JsonNode schema = schemas.path(mapping.getKey());
            assertThat(schema.isMissingNode()).as("schema %s", mapping.getKey()).isFalse();
            final Set<String> fields = Arrays.stream(mapping.getValue().getRecordComponents())
                .map(component -> component.getName()).collect(Collectors.toCollection(TreeSet::new));
            final Set<String> properties = new TreeSet<>();
            schema.path("properties").fieldNames().forEachRemaining(properties::add);
            final Set<String> required = new TreeSet<>();
            schema.path("required").forEach(name -> required.add(name.asText()));
            assertThat(properties).as("properties of %s", mapping.getKey()).isEqualTo(fields);
            assertThat(required).as("required fields of %s", mapping.getKey()).isEqualTo(fields);
        }
    }

    @Test
    @DisplayName("lists the kinds of elements and states of the server")
    void shouldMatchTheEnumerations() {
        final JsonNode schemas = contract.path("components").path("schemas");
        assertThat(values(schemas.path("ElementKind"))).containsExactlyElementsOf(Arrays.stream(
            ElementRef.Kind.values()).map(Enum::name).toList());
        assertThat(values(schemas.path("ApplicationState"))).containsExactlyElementsOf(Arrays.stream(
            ApplicationCard.State.values()).map(Enum::name).toList());
    }

    private static List<String> values(final JsonNode schema) {
        final List<String> values = new ArrayList<>();
        schema.path("enum").forEach(value -> values.add(value.asText()));
        return values;
    }
}
