package de.kimmlingen.dddlens.domain.deployment;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class DeploymentProposalTest {

    private static final String APPLICATION = "kind: Application\n";

    private static DefinitionFiles.File file(final String path, final String text) {
        return new DefinitionFiles.File(path, text);
    }

    @Test
    @DisplayName("proposes the folders with definitions of deliveries, not the templates of a chart")
    void shouldProposeDefinitionFolders() {
        final var source = new DeploymentProposal().propose("../shop-deploy", "HEAD", List.of(
            file("apps/test/order.yaml", APPLICATION),
            file("apps/prod/order.yaml", APPLICATION.replace("Application", "ApplicationSet")),
            file("charts/root/templates/apps.yaml", APPLICATION),
            file("charts/root/Chart.yaml", "name: root\n"),
            file("apps/test/config.yaml", "kind: ConfigMap\n")),
            Set.of("apps/test/order.yaml", "apps/prod/order.yaml", "charts/root/templates/apps.yaml"));

        assertThat(source).hasValueSatisfying(proposed -> {
            assertThat(proposed.repository()).isEqualTo("../shop-deploy");
            assertThat(proposed.ref()).isEqualTo("HEAD");
            assertThat(proposed.paths()).containsExactly("apps/prod", "apps/test");
            assertThat(proposed.charts()).isEmpty();
        });
        assertThat(new DeploymentProposal().propose("x", null, List.of(file("app.yaml", APPLICATION)),
            Set.of("app.yaml")))
            .hasValueSatisfying(proposed -> assertThat(proposed.paths()).isEmpty());
    }

    @Test
    @DisplayName("proposes the charts with an environment per file of values, without the charts they bring along")
    void shouldProposeCharts() {
        final var source = new DeploymentProposal().propose("../order", null, List.of(
            file("helm/order/Chart.yaml", "name: order\n"),
            file("helm/order/values.yaml", ""),
            file("helm/order/values-prod.yaml", ""),
            file("helm/order/values-test.yaml", ""),
            file("helm/order/charts/postgresql/Chart.yaml", "name: postgresql\n"),
            file("helm/ui/Chart.yaml", "name: ui\n")), Set.of());

        assertThat(source).hasValueSatisfying(proposed -> {
            assertThat(proposed.ref()).isEqualTo("main");
            assertThat(proposed.paths()).isEmpty();
            assertThat(proposed.charts()).extracting(DeploymentSettings.ChartSetting::path)
                .containsExactly("helm/order", "helm/ui");
            assertThat(proposed.charts().getFirst().environments()).extracting(
                DeploymentSettings.ChartEnvironment::name, DeploymentSettings.ChartEnvironment::values)
                .containsExactly(tuple("prod", List.of("helm/order/values-prod.yaml")),
                    tuple("test", List.of("helm/order/values-test.yaml")));
            assertThat(proposed.charts().get(1).environments()).extracting(
                DeploymentSettings.ChartEnvironment::name).containsExactly("default");
        });
        assertThat(new DeploymentProposal().propose("x", null, List.of(file("Chart.yaml", "name: x\n")),
            Set.of()))
            .hasValueSatisfying(proposed -> assertThat(proposed.charts().getFirst().path()).isEqualTo("."));
        assertThat(new DeploymentProposal().propose("x", null, List.of(file("config.yaml", "a: 1\n")),
            Set.of())).isEmpty();
    }
}
