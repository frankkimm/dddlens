package de.kimmlingen.dddlens.adapter.out.deployment.argocd;

import de.kimmlingen.dddlens.adapter.out.deployment.Fixtures;
import de.kimmlingen.dddlens.domain.deployment.DeliveryDefinition;
import de.kimmlingen.dddlens.spi.deployment.DefinitionFact;
import de.kimmlingen.dddlens.spi.deployment.DeploymentFiles;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Definitions of Argo CD")
class ArgoCdExtensionTest {

    private static final String CHARTS = "https://git.example.com/shop/charts.git";
    private static final String DEPLOY = "https://git.example.com/shop/shop-deploy.git";

    private final ArgoCdExtension extension = new ArgoCdExtension();

    private List<DefinitionFact> read(final String folder) {
        return extension.definitions(Fixtures.files("shop-deploy", "main", folder));
    }

    @Test
    @DisplayName("generates one application per element of a list with values from a second source in order")
    void shouldReadApplicationSet() {
        final List<DefinitionFact> generated = read("apps/children").stream()
            .filter(fact -> fact.kind() == DeliveryDefinition.Kind.GENERATED).toList();

        assertThat(generated).extracting(DefinitionFact::name).containsExactly("order-test", "order-prod");
        final DefinitionFact prod = generated.get(1);
        assertThat(prod.namespace()).isEqualTo("shop-prod");
        assertThat(prod.cluster()).isEqualTo("https://kubernetes.default.svc");
        assertThat(prod.file()).isEqualTo("apps/children/order.yaml");
        assertThat(prod.line()).isEqualTo(1);
        assertThat(prod.sources()).hasSize(2);
        final DeliveryDefinition.Source chart = prod.sources().getFirst();
        assertThat(chart.repository()).isEqualTo(CHARTS);
        assertThat(chart.ref()).isEqualTo("v1.0");
        assertThat(chart.path()).isEqualTo("charts/order");
        assertThat(chart.values()).containsExactly(
            new DeliveryDefinition.ValuesReference(CHARTS, "v1.0", "charts/order/values.yaml"),
            new DeliveryDefinition.ValuesReference(DEPLOY, "main", "env/prod/values-order.yaml"));
        assertThat(prod.sources().get(1).reference()).isEqualTo("values");
        assertThat(prod.sources().get(1).path()).isNull();
    }

    @Test
    @DisplayName("reads single applications, also of products outside the workspace and with missing branches")
    void shouldReadApplications() {
        assertThat(read("apps/children").stream().filter(fact -> fact.kind() == DeliveryDefinition.Kind.SINGLE))
            .extracting(fact -> fact.name() + "@" + fact.sources().getFirst().ref() + ":" + fact.namespace())
            .containsExactly("inventory-test@main:shop-test", "order-dev@dev:shop-dev", "shipping-test@main:shop-test");
    }

    @Test
    @DisplayName("marks an application of applications as a folder of further definitions")
    void shouldReadApplicationOfApplications() {
        final DefinitionFact root = read("apps").stream().filter(fact -> "shop-root".equals(fact.name()))
            .findFirst().orElseThrow();

        assertThat(root.kind()).isEqualTo(DeliveryDefinition.Kind.AGGREGATE);
        assertThat(root.sources()).singleElement().satisfies(source -> {
            assertThat(source.recurse()).isTrue();
            assertThat(source.path()).isEqualTo("apps/children");
        });
    }

    @Test
    @DisplayName("leaves out files that are no definitions and resolves paths of values relative to the chart")
    void shouldIgnoreOtherFiles() {
        final List<DefinitionFact> facts = extension.definitions(new DeploymentFiles("r", "main", List.of(
            new DeploymentFiles.File("values.yaml", "replicas: 1\n"),
            new DeploymentFiles.File("broken.yaml", "kind: [\n"),
            new DeploymentFiles.File("app.yaml", """
                # comment
                apiVersion: argoproj.io/v1alpha1
                kind: Application
                metadata:
                  name: x
                spec:
                  source:
                    repoURL: r
                    path: charts/x
                    helm:
                      releaseName: y
                      valueFiles: [../common/values.yaml, $missing/v.yaml]
                  destination:
                    name: in-cluster
                """))));

        assertThat(facts).singleElement().satisfies(fact -> {
            assertThat(fact.line()).isEqualTo(2);
            assertThat(fact.releaseName()).isEqualTo("y");
            assertThat(fact.cluster()).isEqualTo("in-cluster");
            assertThat(fact.sources().getFirst().values()).containsExactly(
                new DeliveryDefinition.ValuesReference("r", null, "charts/common/values.yaml"));
        });
        assertThat(extension.describe().id()).isEqualTo("argocd");
    }
}
