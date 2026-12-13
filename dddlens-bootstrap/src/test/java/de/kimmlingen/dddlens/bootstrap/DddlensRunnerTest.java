package de.kimmlingen.dddlens.bootstrap;

import de.kimmlingen.dddlens.application.diagrams.port.in.GenerateDiagramsCommand;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.port.in.BuildModelCommand;
import de.kimmlingen.dddlens.application.rolemodel.port.in.BuildModelResult;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.fixture.FixtureOrder;
import de.kimmlingen.dddlens.bootstrap.fixture.FixtureValue;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs the wired use cases against the fixture classes of this module, without any build tool.
 */
@DisplayName("DddlensRunner")
class DddlensRunnerTest {

    private static final String VALUES = """
        version: 1
        basePackage: de.kimmlingen.dddlens.bootstrap
        scope:
          packages: [fixture..]
        rules:
          - { package: fixture, role: VALUE_OBJECT }
        """;

    private static final String AGGREGATE_WITHOUT_IDENTITY = VALUES + """
        classes:
          - { class: fixture.FixtureOrder, role: AGGREGATE_ROOT }
        """;

    @TempDir
    private Path directory;

    @Test
    @DisplayName("builds the model and writes diagrams and report")
    void shouldRunAllUseCases() throws Exception {
        final GenerationResult result = new DddlensRunner().run(request(VALUES));

        assertThat(result.successful()).isTrue();
        assertThat(result.files()).isNotEmpty().allSatisfy(file -> assertThat(file).exists());
        assertThat(directory.resolve("out/domain/overview.nomnoml")).exists();
        assertThat(result.report()).isEqualTo(directory.resolve("out/report.md")).exists();
    }

    @Test
    @DisplayName("builds the model only, with the roles of the configuration, and writes nothing")
    void shouldBuildModelOnly() throws Exception {
        final BuildModelResult result = new DddlensRunner().buildModel(request(VALUES));

        assertThat(result.configuration().basePackage()).isEqualTo("de.kimmlingen.dddlens.bootstrap");
        assertThat(result.model().roles().get(TypeRef.of(FixtureValue.class.getName())).dddRole()
            .map(resolved -> resolved.effective().role())).contains(Role.VALUE_OBJECT);
        assertThat(directory.resolve("out")).doesNotExist();
    }

    @Test
    @DisplayName("reports error findings and still writes the report")
    void shouldReportErrorFindings() throws Exception {
        final GenerationResult result = new DddlensRunner().run(request(AGGREGATE_WITHOUT_IDENTITY));

        assertThat(result.successful()).isFalse();
        assertThat(result.errorCount()).isPositive();
        assertThat(directory.resolve("out/report.md")).exists();
    }

    @Test
    @DisplayName("fails with an explaining error for a missing or invalid configuration")
    void shouldRejectInvalidConfiguration() throws Exception {
        final DddlensRequest missing = new DddlensRequest(directory.resolve("missing.yaml"),
            List.of(fixtureClasses()), List.of(), directory.resolve("out"), false);

        assertThatThrownBy(() -> new DddlensRunner().run(missing)).isInstanceOf(DddlensException.class);
        assertThatThrownBy(() -> new DddlensRunner().run(request("version: 2\n")))
            .isInstanceOf(DddlensException.class);
    }

    @Test
    @DisplayName("offers the wired use cases to primary adapters")
    void shouldOfferUseCases() throws Exception {
        final DddlensRunner runner = new DddlensRunner();
        final DddlensRequest request = request(VALUES);
        final AnalysisInput input = new AnalysisInput(request.analysisEntries(), request.classpath());

        final BuildModelResult model = runner.buildArchitectureModel()
            .execute(new BuildModelCommand(request.configFile(), input, false));
        final GenerationResult result = runner.generateDiagrams()
            .execute(new GenerateDiagramsCommand(model, input, request.outputDirectory()));

        assertThat(result.successful()).isTrue();
        assertThat(directory.resolve("out/report.md")).exists();
    }

    @Test
    @DisplayName("runs a workspace with the wired use case and writes the entry page")
    void shouldRunWorkspace() throws Exception {
        final Path classes = fixtureClasses();
        Files.createDirectories(directory.resolve("fixture"));
        // without images: the resolution of this test knows no renderer
        Files.writeString(directory.resolve("fixture/dddlens.yaml"), VALUES
            + "output:\n  formats: [nomnoml, plantuml, html]\n");
        final Path workspace = Files.writeString(directory.resolve("dddlens-workspace.yaml"), """
            version: 1
            system:
              formats: [nomnoml, plantuml, html]
            applications:
              - name: fixture
                analysis: com.example:fixture:1.0
            """);
        final DddlensRunner runner = new DddlensRunner(
            (analysis, classpath, repository) -> new AnalysisInput(List.of(classes), List.of()));

        final WorkspaceResult result = runner.runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, null, null));

        assertThat(result.successful()).isTrue();
        assertThat(result.index()).isEqualTo(directory.resolve("index.html")).exists();
        assertThat(directory.resolve("fixture/report.md")).exists();
        assertThat(new DddlensRunner().runWorkspace()).isNotNull();
    }

    private DddlensRequest request(final String configuration) throws IOException, URISyntaxException {
        final Path config = directory.resolve("dddlens.yaml");
        Files.writeString(config, configuration);
        return new DddlensRequest(config, List.of(fixtureClasses()), List.of(), directory.resolve("out"), false);
    }

    private static Path fixtureClasses() throws URISyntaxException {
        return Path.of(FixtureOrder.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    }
}
