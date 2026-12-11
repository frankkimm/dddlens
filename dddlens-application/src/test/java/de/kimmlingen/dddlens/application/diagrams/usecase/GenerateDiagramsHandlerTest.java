package de.kimmlingen.dddlens.application.diagrams.usecase;

import de.kimmlingen.dddlens.application.adaptermodel.service.AdapterModelService;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerateDiagramsCommand;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import de.kimmlingen.dddlens.application.diagrams.service.DocumentationService;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.port.in.BuildModelResult;
import de.kimmlingen.dddlens.application.rolemodel.service.ModelAssemblyService;
import de.kimmlingen.dddlens.application.testsupport.RenderingFixture;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.role.Role;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("GenerateDiagramsHandler")
class GenerateDiagramsHandlerTest {

    @Test
    @DisplayName("renders with the documentation flow and returns files, findings and report")
    void shouldDelegateToDocumentationService() {
        final Path output = Path.of("out");
        final Finding error = RenderingFixture.error();
        final DddlensConfiguration configuration = RenderingFixture.configuration(false, false,
            new DddlensConfiguration.OutputConfig(null, null, null, null, null, null, null, null, false));
        final DocumentationService service = new DocumentationService(
            file -> configuration, input -> null, new ModelAssemblyService(List.of()),
            new AdapterModelService((model, config, input) -> AdapterModel.empty(), (input, directory) -> List.of()),
            new RenderingFixture().service(), (model, environment) -> new Document("report.md", ""),
            (model, environment) -> new Document("model.json", "{}"),
            (directory, diagrams, documents, obsoleteFiles, environment) -> List.of(directory.resolve("report.md")));

        final GenerationResult result = new GenerateDiagramsHandler(service).execute(new GenerateDiagramsCommand(
            new BuildModelResult(RenderingFixture.model(Role.AGGREGATE_ROOT, error), configuration),
            new AnalysisInput(null, null), output));

        assertThat(result.files()).containsExactly(output.resolve("report.md"));
        assertThat(result.findings()).containsExactly(error);
        assertThat(result.report()).isEqualTo(output.resolve("report.md"));
        assertThat(result.successful()).isFalse();
    }
}
