package de.kimmlingen.dddlens.adapter.out.yaml.deployment;

import de.kimmlingen.dddlens.domain.deployment.ChartRequest;
import de.kimmlingen.dddlens.domain.deployment.DefinitionFiles;
import de.kimmlingen.dddlens.domain.deployment.DeliveryDefinition;
import de.kimmlingen.dddlens.domain.deployment.RenderResult;
import de.kimmlingen.dddlens.domain.deployment.Resource;
import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import de.kimmlingen.dddlens.domain.deployment.ResourceIcon;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import de.kimmlingen.dddlens.spi.deployment.ConceptFact;
import de.kimmlingen.dddlens.spi.deployment.DefinitionFact;
import de.kimmlingen.dddlens.spi.deployment.DeploymentExtension;
import de.kimmlingen.dddlens.spi.deployment.DeploymentFiles;
import de.kimmlingen.dddlens.spi.deployment.IconFact;
import de.kimmlingen.dddlens.spi.deployment.ResourceDocument;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Deliveries understood by extensions")
class DeploymentExtensionsAdapterTest {

    private static final ChartRequest REQUEST = new ChartRequest(Path.of("chart"), List.of(), "order", "shop",
        Duration.ofSeconds(5), null);

    /** Stand-in of an extension. */
    private record StubExtension(String id, String manifests) implements DeploymentExtension {

        @Override
        public Extension describe() {
            return Extension.builtIn(id, ExtensionKind.DEPLOYMENT);
        }

        @Override
        public List<DefinitionFact> definitions(final DeploymentFiles files) {
            return files.files().stream().map(file -> new DefinitionFact(id + "-" + file.path(),
                DeliveryDefinition.Kind.SINGLE, List.of(), "shop", null, null, file.path(), 2)).toList();
        }

        @Override
        public de.kimmlingen.dddlens.spi.deployment.RenderResult render(
                final de.kimmlingen.dddlens.spi.deployment.ChartRequest request) {
            assertThat(Thread.currentThread().getContextClassLoader()).isSameAs(getClass().getClassLoader());
            return manifests == null ? de.kimmlingen.dddlens.spi.deployment.RenderResult.NOT_AVAILABLE
                : new de.kimmlingen.dddlens.spi.deployment.RenderResult(manifests, null, null);
        }

        @Override
        public Optional<ConceptFact> interpret(final ResourceDocument document) {
            return "Service".equals(document.kind()) ? Optional.of(new ConceptFact(new ResourceConcept
                .ServiceEndpoint(Map.of("app", "order"), null), List.of("Deployment/order"))) : Optional.empty();
        }

        @Override
        public List<IconFact> icons() {
            return List.of(new IconFact("Service", ResourceIcon.Origin.OFFICIAL, "<svg id='" + id + "'/>", null,
                null));
        }
    }

    @Test
    @DisplayName("renders with the first extension that can and interprets the documents")
    void shouldRenderAndInterpret() {
        final DeploymentExtensionsAdapter adapter = new DeploymentExtensionsAdapter(List.of(
            new StubExtension("b-render", """
                # Source: order/templates/service.yaml
                apiVersion: v1
                kind: Service
                metadata:
                  name: order
                  labels:
                    app: order
                ---
                apiVersion: v1
                kind: ConfigMap
                metadata:
                  name: settings
                """), new StubExtension("a-none", null)));

        final RenderResult result = adapter.render(REQUEST);

        assertThat(result.successful()).isTrue();
        assertThat(result.resources()).extracting(Resource::key).containsExactly("Service/order",
            "ConfigMap/settings");
        final Resource service = result.resources().getFirst();
        assertThat(service.template()).isEqualTo("templates/service.yaml");
        assertThat(service.labels()).containsEntry("app", "order");
        assertThat(service.references()).containsExactly("Deployment/order");
        assertThat(service.concept()).isInstanceOf(ResourceConcept.ServiceEndpoint.class);
        assertThat(adapter.icons().get("Service").svg()).contains("a-none");
        assertThat(adapter.available()).isTrue();
    }

    @Test
    @DisplayName("reports a missing tool and maps the definitions with their origin")
    void shouldReportMissingTool() {
        final DeploymentExtensionsAdapter adapter = new DeploymentExtensionsAdapter(List.of(
            new StubExtension("none", null)));

        assertThat(adapter.render(REQUEST).failure()).isEqualTo(RenderResult.Failure.NOT_AVAILABLE);
        assertThat(adapter.render(REQUEST).message()).contains("no tool");
        assertThat(adapter.definitions(new DefinitionFiles("r", "main", List.of(new DefinitionFiles.File(
            "apps/a.yaml", "")))).getFirst().origin()).isEqualTo(new DeliveryDefinition.Origin("r", "main",
                "apps/a.yaml", 2));
        assertThat(new DeploymentExtensionsAdapter(List.of()).available()).isFalse();
        assertThat(new DeploymentExtensionsAdapter(List.of(), "cannot be resolved").unavailable())
            .isEqualTo("cannot be resolved");
        assertThat(adapter.unavailable()).isEmpty();
    }
}
