package de.kimmlingen.dddlens.adapter.out.deployment.helm;

import de.kimmlingen.dddlens.adapter.out.deployment.Fixtures;
import de.kimmlingen.dddlens.spi.deployment.ChartRequest;
import de.kimmlingen.dddlens.spi.deployment.DependencyBuild;
import de.kimmlingen.dddlens.spi.deployment.RenderResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Rendering of charts")
class HelmExtensionTest {

    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT)
        .startsWith("windows");

    private static final Path CHART = Fixtures.ROOT.resolve("repositories/charts/main/charts/order");
    private static final Path PROD = Fixtures.ROOT.resolve("repositories/shop-deploy/main/env/prod/values-order.yaml");

    @TempDir
    private Path dir;

    private static ChartRequest request(final Path chart, final List<Path> values, final Path tool) {
        return new ChartRequest(chart, values, "order-prod", "shop-prod", Duration.ofSeconds(60), tool);
    }

    @Test
    @DisplayName("renders with helm-java the same way every time, with values in order, loops and tpl")
    void shouldRenderWithLibrary() {
        final HelmExtension extension = new HelmExtension();

        final RenderResult first = extension.render(request(CHART, List.of(CHART.resolve("values.yaml"), PROD),
            null));
        final RenderResult second = extension.render(request(CHART, List.of(CHART.resolve("values.yaml"), PROD),
            null));

        assertThat(first.successful()).as(first.message()).isTrue();
        assertThat(first.manifests()).isEqualTo(second.manifests())
            .contains("# Source: order/templates/deployment.yaml", "replicas: 3", "kind: HorizontalPodAutoscaler",
                "kind: VirtualService", "value: \"shop-prod\"", "name: QUEUE_NAME");
    }

    @Test
    @DisplayName("reads a folder without Chart.yaml or a YAML file as plain manifests, each document with its file")
    void shouldReadPlainManifests() throws IOException {
        final Path folder = dir.resolve("config");
        Files.createDirectories(folder.resolve("mesh"));
        Files.writeString(folder.resolve("10-gateway.yaml"), "---\nkind: Gateway\nmetadata:\n  name: shop\n",
            StandardCharsets.UTF_8);
        Files.writeString(folder.resolve("mesh/20-rules.yml"), "kind: VirtualService\n---\nkind: DestinationRule\n",
            StandardCharsets.UTF_8);
        Files.writeString(folder.resolve("README.md"), "not a manifest", StandardCharsets.UTF_8);

        final RenderResult read = new HelmExtension().render(request(folder, List.of(), null));

        assertThat(read.successful()).isTrue();
        assertThat(read.manifests()).isEqualTo("---\n# Source: config/10-gateway.yaml\nkind: Gateway\nmetadata:\n"
            + "  name: shop\n---\n# Source: config/mesh/20-rules.yml\nkind: VirtualService\n---\n"
            + "# Source: config/mesh/20-rules.yml\nkind: DestinationRule\n");
        assertThat(PlainManifests.applies(CHART)).isFalse();
        assertThat(PlainManifests.applies(folder.resolve("README.md"))).isFalse();
        assertThat(new HelmExtension().render(request(folder.resolve("mesh/20-rules.yml"), List.of(), null))
            .manifests()).isEqualTo("---\n# Source: mesh/20-rules.yml\nkind: VirtualService\n---\n"
                + "# Source: mesh/20-rules.yml\nkind: DestinationRule\n");
    }

    @Test
    @DisplayName("renders a chart without its missing dependencies and names each of them")
    void shouldRenderWithoutMissingDependencies() throws IOException {
        final Path chart = chart("shop", "apiVersion: v2\nname: shop\nversion: 0.1.0\ndependencies:\n"
            + "  - name: postgresql\n    version: 12.1.0\n    repository: https://charts.example.com\n"
            + "  - name: cache\n    version: 1.0.0\n    repository: file://../cache\n"
            + "  - name: queue\n    version: 2.0.0\n", "kind: ConfigMap\nmetadata:\n  name: shop\n");
        Files.writeString(chart.resolve("Chart.lock"), "dependencies: []\n", StandardCharsets.UTF_8);
        // one dependency as a folder, one as an archive: both are at hand
        Files.createDirectories(chart.resolve("charts/cache/templates"));
        Files.writeString(chart.resolve("charts/cache/Chart.yaml"), "apiVersion: v2\nname: cache\nversion: 1.0.0\n",
            StandardCharsets.UTF_8);
        Files.writeString(chart.resolve("charts/cache/templates/a.yaml"), "kind: Service\nmetadata:\n  name: cache\n",
            StandardCharsets.UTF_8);
        Files.writeString(chart.resolve("charts/queue-2.0.0.tgz"), "", StandardCharsets.UTF_8);

        assertThat(ChartDependencies.missing(chart)).containsExactly(
            new RenderResult.Dependency("postgresql", "12.1.0", "https://charts.example.com"));
        Files.delete(chart.resolve("charts/queue-2.0.0.tgz"));
        assertThat(ChartDependencies.missing(chart)).extracting(RenderResult.Dependency::name)
            .containsExactly("postgresql", "queue");

        final RenderResult result = new HelmExtension().render(request(chart, List.of(), null));

        assertThat(result.successful()).as(result.message()).isTrue();
        assertThat(result.manifests()).contains("# Source: shop/templates/a.yaml", "# Source: shop/charts/cache/");
        assertThat(result.omitted()).extracting(RenderResult.Dependency::name).containsExactly("postgresql", "queue");
        // the chart itself stays as it was
        assertThat(Files.readString(chart.resolve("Chart.yaml"), StandardCharsets.UTF_8)).contains("postgresql");
    }

    @Test
    @DisplayName("names the missing dependencies of apiVersion v1 and also when the chart needs what they bring")
    void shouldNameDependenciesTheChartNeeds() throws IOException {
        final Path chart = chart("legacy", "apiVersion: v1\nname: legacy\nversion: 0.1.0\n",
            "kind: {{ include \"postgresql.fullname\" . }}\n");
        Files.writeString(chart.resolve("requirements.yaml"), "dependencies:\n  - name: postgresql\n"
            + "    version: 12.1.0\n", StandardCharsets.UTF_8);

        final RenderResult result = new HelmExtension().render(request(chart, List.of(), null));

        assertThat(result.failure()).isEqualTo(RenderResult.Failure.FAILED);
        assertThat(result.message()).doesNotContain("dddlens-chart");
        assertThat(result.omitted()).containsExactly(new RenderResult.Dependency("postgresql", "12.1.0", ""));
        assertThat(ChartDependencies.delete(null)).isTrue();
    }

    @Test
    @DisplayName("renders the dependencies helm dependency build placed as archive and those unpacked as folder")
    void shouldRenderBuiltDependencies() throws IOException {
        final Path database = chart("database", "apiVersion: v2\nname: database\nversion: 1.0.0\n",
            "kind: StatefulSet\nmetadata:\n  name: {{ .Release.Name }}-database\n");
        final Path shop = chart("shop", "apiVersion: v2\nname: shop\nversion: 0.1.0\ndependencies:\n"
            + "  - name: database\n    version: 1.0.0\n    repository: file://../" + database.getFileName()
                + "\n  - name: cache\n    version: 1.0.0\n",
            "kind: ConfigMap\nmetadata:\n  name: shop\n");
        Files.createDirectories(shop.resolve("charts/cache/templates"));
        Files.writeString(shop.resolve("charts/cache/Chart.yaml"), "apiVersion: v2\nname: cache\nversion: 1.0.0\n",
            StandardCharsets.UTF_8);
        Files.writeString(shop.resolve("charts/cache/templates/a.yaml"), "kind: Service\nmetadata:\n  name: cache\n",
            StandardCharsets.UTF_8);
        assertThat(ChartDependencies.missing(shop)).extracting(RenderResult.Dependency::name)
            .containsExactly("database");

        // what a user runs in the chart folder before dddlens: the archive lands in charts/
        new com.marcnuri.helm.Helm(shop).dependency().build().call();
        assertThat(shop.resolve("charts/database-1.0.0.tgz")).isRegularFile();

        final RenderResult result = new HelmExtension().render(request(shop, List.of(), null));

        assertThat(result.successful()).as(result.message()).isTrue();
        assertThat(result.omitted()).isEmpty();
        assertThat(result.manifests()).contains("# Source: shop/templates/a.yaml",
            "# Source: shop/charts/database/templates/a.yaml", "name: order-prod-database",
            "# Source: shop/charts/cache/templates/a.yaml");
    }

    @Test
    @DisplayName("lädt fehlende Unter-Charts aus einem lokalen Repository nach, danach rendert die Erweiterung sie mit")
    void shouldFetchMissingDependencies() throws IOException {
        final Path database = chart("database", "apiVersion: v2\nname: database\nversion: 1.0.0\n",
            "kind: StatefulSet\nmetadata:\n  name: {{ .Release.Name }}-database\n");
        final Path shop = chart("shop", "apiVersion: v2\nname: shop\nversion: 0.1.0\ndependencies:\n"
            + "  - name: database\n    version: 1.0.0\n    repository: file://../" + database.getFileName() + "\n",
            "kind: ConfigMap\nmetadata:\n  name: shop\n");
        final HelmExtension extension = new HelmExtension();
        assertThat(extension.render(request(shop, List.of(), null)).omitted()).isNotEmpty();

        final DependencyBuild built = extension.buildDependencies(shop, Duration.ofSeconds(60));

        assertThat(built.successful()).as(built.message()).isTrue();
        assertThat(shop.resolve("charts/database-1.0.0.tgz")).isRegularFile();
        final RenderResult result = extension.render(request(shop, List.of(), null));
        assertThat(result.omitted()).isEmpty();
        assertThat(result.manifests()).contains("name: order-prod-database");
        // nothing missing any more: nothing to fetch
        assertThat(extension.buildDependencies(shop, Duration.ofSeconds(60)).successful()).isTrue();
    }

    @Test
    @DisplayName("meldet ein unbekanntes Unter-Chart als Ergebnis, ohne Ausnahme")
    void shouldReportUnknownDependency() throws IOException {
        final Path database = chart("database", "apiVersion: v2\nname: database\nversion: 1.0.0\n",
            "kind: StatefulSet\nmetadata:\n  name: db\n");
        final Path shop = chart("shop", "apiVersion: v2\nname: shop\nversion: 0.1.0\ndependencies:\n"
            + "  - name: database\n    version: 9.9.9\n    repository: file://../" + database.getFileName() + "\n",
            "kind: ConfigMap\nmetadata:\n  name: shop\n");

        final DependencyBuild built = new HelmExtension().buildDependencies(shop, Duration.ofSeconds(60));

        assertThat(built.successful()).isFalse();
        assertThat(built.message()).isNotEmpty();
    }

    @Test
    @DisplayName("lädt über ein installiertes helm nach, hält dessen Zeitgrenze ein, meldet fehlende Wege")
    void shouldFetchWithInstalledHelm() throws IOException {
        final Path shop = chart("shop", "apiVersion: v2\nname: shop\nversion: 0.1.0\ndependencies:\n"
            + "  - name: database\n    version: 1.0.0\n    repository: https://charts.example.com\n",
            "kind: ConfigMap\nmetadata:\n  name: shop\n");
        final Path slow = script("slow", WINDOWS ? "@ping -n 6 127.0.0.1 >nul\r\n" : "#!/bin/sh\nsleep 5\n");
        final String error = "Error: failed to fetch https://charts.example.com/index.yaml : 401 Unauthorized";
        final Path denied = script("denied", WINDOWS ? "@echo " + error + " 1>&2\r\n@exit /b 1\r\n"
            : "#!/bin/sh\necho '" + error + "' >&2\nexit 1\n");
        final Path fine = script("fine", WINDOWS ? "@exit /b 0\r\n" : "#!/bin/sh\nexit 0\n");
        final HelmProcess process = new HelmProcess();

        assertThat(process.buildDependencies(slow, shop, Duration.ofMillis(300)).outcome())
            .isEqualTo(DependencyBuild.Outcome.TIMEOUT);
        assertThat(process.buildDependencies(denied, shop, Duration.ofSeconds(30)).outcome())
            .isEqualTo(DependencyBuild.Outcome.UNAUTHORIZED);
        assertThat(process.buildDependencies(fine, shop, Duration.ofSeconds(30)).successful()).isTrue();
        final HelmLibrary none = new HelmLibrary() {
            @Override
            synchronized boolean available() {
                return false;
            }
        };
        assertThat(new HelmExtension(none, new HelmProcess(Map.of("PATH", dir.toString()), "Linux"))
            .buildDependencies(shop, Duration.ofSeconds(30)).outcome())
            .isEqualTo(DependencyBuild.Outcome.NOT_AVAILABLE);
    }

    private Path chart(final String name, final String descriptor, final String template) throws IOException {
        final Path chart = dir.resolve(name);
        Files.createDirectories(chart.resolve("templates"));
        Files.writeString(chart.resolve("Chart.yaml"), descriptor, StandardCharsets.UTF_8);
        Files.writeString(chart.resolve("templates/a.yaml"), template, StandardCharsets.UTF_8);
        return chart;
    }

    @Test
    @DisplayName("reports an error of the chart with the message of Helm")
    void shouldReportBrokenChart() throws IOException {
        final Path chart = dir.resolve("broken");
        Files.createDirectories(chart.resolve("templates"));
        Files.writeString(chart.resolve("Chart.yaml"), "apiVersion: v2\nname: broken\nversion: 0.1.0\n",
            StandardCharsets.UTF_8);
        Files.writeString(chart.resolve("templates/a.yaml"), "kind: {{ .Values.missing.deeper }}\n",
            StandardCharsets.UTF_8);

        final RenderResult result = new HelmExtension().render(request(chart, List.of(), null));

        assertThat(result.failure()).isEqualTo(RenderResult.Failure.FAILED);
        assertThat(result.message()).contains("nil pointer");
    }

    @Test
    @DisplayName("falls back to an installed helm, keeps its time limit and says when there is no way to render")
    void shouldFallBack() throws IOException {
        final Path slow = script("slow", WINDOWS ? "@ping -n 6 127.0.0.1 >nul\r\n" : "#!/bin/sh\nsleep 5\n");
        final Path failing = script("failing", WINDOWS ? "@echo Error: chart broken 1>&2\r\n@exit /b 1\r\n"
            : "#!/bin/sh\necho 'Error: chart broken' >&2\nexit 1\n");
        final HelmProcess process = new HelmProcess();
        final HelmLibrary none = new HelmLibrary() {
            @Override
            synchronized boolean available() {
                return false;
            }
        };

        assertThat(process.render(slow, new ChartRequest(CHART, List.of(), "a", "b", Duration.ofMillis(300), null))
            .failure()).isEqualTo(RenderResult.Failure.TIMEOUT);
        assertThat(new HelmExtension(none, process).render(request(CHART, List.of(), failing)).message())
            .isEqualTo("Error: chart broken");
        assertThat(new HelmExtension(none, new HelmProcess(Map.of("PATH", dir.toString()), "Linux"))
            .render(request(CHART, List.of(), null))).satisfies(result -> {
                assertThat(result.failure()).isEqualTo(RenderResult.Failure.NOT_AVAILABLE);
                assertThat(result.message()).contains("com.marcnuri.helm-java:");
            });
    }

    @Test
    @DisplayName("finds helm on the path")
    void shouldFindHelm() throws IOException {
        final Path helm = script("helm", "#!/bin/sh\n");
        final Path renamed = Files.move(helm, dir.resolve(WINDOWS ? "helm.exe" : "helm"));

        assertThat(new HelmProcess(Map.of("PATH", dir.toString()), WINDOWS ? "Windows 11" : "Linux").find())
            .contains(renamed);
        assertThat(new HelmProcess(Map.of(), "Linux").find()).isEmpty();
    }

    private Path script(final String name, final String text) throws IOException {
        final Path file = dir.resolve(WINDOWS ? name + ".cmd" : name);
        Files.writeString(file, text, StandardCharsets.UTF_8);
        file.toFile().setExecutable(true);
        return file;
    }
}
