package de.kimmlingen.dddlens.application.rolemodel.usecase;

import de.kimmlingen.dddlens.application.adaptermodel.service.AdapterModelService;
import de.kimmlingen.dddlens.application.diagrams.service.DocumentationService;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.application.rolemodel.port.in.BuildModelCommand;
import de.kimmlingen.dddlens.application.rolemodel.port.in.BuildModelResult;
import de.kimmlingen.dddlens.application.rolemodel.service.ModelAssemblyService;
import de.kimmlingen.dddlens.application.testsupport.RenderingFixture;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("BuildArchitectureModelHandler")
class BuildArchitectureModelHandlerTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");

    private final List<Object> received = new ArrayList<>();

    @Test
    @DisplayName("builds the model with the documentation flow and returns model and configuration")
    void shouldDelegateToDocumentationService() {
        final Path config = Path.of("dddlens.yaml");
        final AnalysisInput input = new AnalysisInput(List.of(Path.of("classes")), null);
        final DddlensConfiguration configuration = new DddlensConfiguration(1, "com.example", null, null, null, null,
            null, null, null, null);

        final BuildModelResult result = new BuildArchitectureModelHandler(service(configuration))
            .execute(new BuildModelCommand(config, input, true));

        // the configuration of the run, which also carries what the conventions did
        assertThat(result.configuration().withConventions(configuration.conventions())).isEqualTo(configuration);
        assertThat(result.model().types()).containsOnlyKeys(ORDER);
        assertThat(received).containsExactly(config, input);
    }

    private DocumentationService service(final DddlensConfiguration configuration) {
        final TreeMap<TypeRef, TypeInfo> types = new TreeMap<>(Map.of(ORDER, TypeInfo.of(ORDER, TypeKind.CLASS)));
        return new DocumentationService(
            file -> {
                received.add(file);
                return configuration;
            },
            input -> {
                received.add(input);
                return new TypeInventory(types);
            },
            new ModelAssemblyService(List.of()),
            new AdapterModelService((model, config, input) -> AdapterModel.empty(), (input, directory) -> List.of()),
            new RenderingFixture().service(), (model, environment) -> null, (model, environment) -> null,
            (directory, diagrams, documents, obsoleteFiles, environment) -> List.of());
    }
}
