package de.kimmlingen.dddlens.adapter.out.deployment.helm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import de.kimmlingen.dddlens.spi.deployment.ChartRequest;
import de.kimmlingen.dddlens.spi.deployment.RenderResult;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The chart of dddlens itself ({@code charts/dddlens}) renders with each of its values files and follows the rules
 * the operations view checks: limits, probes, a fixed state of the image, no root, no ingress unless asked for.
 */
@DisplayName("Chart of dddlens")
class OwnChartTest {

    private static final Path CHART = Path.of("../charts/dddlens").toAbsolutePath().normalize();

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

    private static final Path ISOLATED = Path.of("src/test/resources/own-chart/values-isolated.yaml")
        .toAbsolutePath();

    private static List<JsonNode> render(final String values) throws IOException {
        return render(CHART.resolve(values));
    }

    private static List<JsonNode> render(final Path values) throws IOException {
        final List<Path> files = new ArrayList<>(List.of(CHART.resolve("values.yaml")));
        if (!CHART.resolve("values.yaml").equals(values)) {
            files.add(values);
        }
        final RenderResult result = new HelmExtension().render(new ChartRequest(CHART, files, "dddlens", "dddlens",
            Duration.ofSeconds(60), null));
        assertThat(result.successful()).as(result.message()).isTrue();
        final List<JsonNode> documents = new ArrayList<>();
        for (final String document : result.manifests().split("(?m)^---$")) {
            final JsonNode node = YAML.readTree(document);
            if (node != null && node.has("kind")) {
                documents.add(node);
            }
        }
        return documents;
    }

    @ParameterizedTest
    @ValueSource(strings = {"values.yaml", "values-docker-desktop.yaml"})
    @DisplayName("renders with limits, probes, a fixed image, without root and without ingress")
    void shouldFollowTheRules(final String values) throws IOException {
        final List<JsonNode> documents = render(values);

        assertThat(documents).extracting(document -> document.path("kind").asText())
            .containsExactlyInAnyOrder("ConfigMap", "PersistentVolumeClaim", "Service", "Deployment");
        final JsonNode pod = documents.stream().filter(document -> "Deployment".equals(document.path("kind")
            .asText())).findFirst().orElseThrow().path("spec").path("template").path("spec");
        assertThat(pod.path("securityContext").path("runAsNonRoot").asBoolean()).isTrue();
        assertThat(pod.path("automountServiceAccountToken").asBoolean(true)).isFalse();
        final JsonNode container = pod.path("containers").get(0);
        final String image = container.path("image").asText();
        assertThat(image).startsWith("dddlens-ui:").doesNotEndWith(":latest").doesNotEndWith(":");
        assertThat(container.path("resources").path("limits").path("memory").asText()).isNotEmpty();
        assertThat(container.path("resources").path("limits").path("cpu").asText()).isNotEmpty();
        for (final String probe : Arrays.asList("startupProbe", "livenessProbe", "readinessProbe")) {
            assertThat(container.path(probe).path("httpGet").path("path").asText()).as(probe)
                .isEqualTo("/api/query/status");
        }
        assertThat(container.path("securityContext").path("allowPrivilegeEscalation").asBoolean(true)).isFalse();
        assertThat(container.path("securityContext").path("readOnlyRootFilesystem").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("puts the central folder, the Maven repository and the temporary files on the volume")
    void shouldKeepTheCentralFolderOnTheVolume() throws IOException {
        final JsonNode container = render("values.yaml").stream().filter(document -> "Deployment".equals(
            document.path("kind").asText())).findFirst().orElseThrow().path("spec").path("template").path("spec")
            .path("containers").get(0);
        final List<String> env = new ArrayList<>();
        container.path("env").forEach(variable -> env.add(variable.path("name").asText() + "="
            + variable.path("value").asText()));

        assertThat(env).contains("DDDLENS_HOME=/var/lib/dddlens", "XDG_CACHE_HOME=/var/lib/dddlens/cache/xdg",
            "JAVA_TOOL_OPTIONS=-Djava.io.tmpdir=/var/lib/dddlens/tmp -Dmaven.repo.local=/var/lib/dddlens/m2");
        final List<String> mounts = new ArrayList<>();
        container.path("volumeMounts").forEach(mount -> mounts.add(mount.path("name").asText() + ":"
            + mount.path("mountPath").asText() + ":" + mount.path("subPath").asText()));
        assertThat(mounts).contains("data:/var/lib/dddlens:dddlens-home");
    }

    @Test
    @DisplayName("writes the workspace file into the ConfigMap and no Secret without credentials")
    void shouldCarryTheWorkspace() throws IOException {
        final List<JsonNode> documents = render("values.yaml");

        assertThat(documents).filteredOn(document -> "ConfigMap".equals(document.path("kind").asText()))
            .singleElement().satisfies(map -> assertThat(map.path("data").path("dddlens-workspace.yaml").asText())
                .contains("version: 1"));
        assertThat(documents).noneMatch(document -> "Secret".equals(document.path("kind").asText()));
    }

    @Test
    @DisplayName("takes Maven settings, Git access, chart repositories and own certificate authorities from Secrets")
    void shouldTakeTheAccessOfAnIsolatedNetworkFromSecrets() throws IOException {
        final List<JsonNode> documents = render(ISOLATED);

        assertThat(documents).noneMatch(document -> "Secret".equals(document.path("kind").asText()));
        final JsonNode pod = documents.stream().filter(document -> "Deployment".equals(document.path("kind")
            .asText())).findFirst().orElseThrow().path("spec").path("template").path("spec");
        final JsonNode container = pod.path("containers").get(0);
        final Map<String, String> env = new HashMap<>();
        container.path("env").forEach(variable -> env.put(variable.path("name").asText(), variable.path("value")
            .asText()));
        assertThat(env).containsEntry("GIT_CONFIG_COUNT", "2")
            .containsEntry("GIT_CONFIG_KEY_0", "credential.helper")
            .containsEntry("GIT_CONFIG_VALUE_0", "store --file=/etc/dddlens/git/git-credentials")
            .containsEntry("GIT_CONFIG_KEY_1", "http.sslCAInfo")
            .containsEntry("HELM_REPOSITORY_CONFIG", "/etc/dddlens/helm/repositories.yaml")
            .containsEntry("SSL_CERT_FILE", "/var/run/dddlens/ca/ca-bundle.crt")
            .containsEntry("HTTPS_PROXY", "http://proxy.example.com:3128");
        assertThat(env.get("GIT_SSH_COMMAND")).contains("StrictHostKeyChecking=yes", "/etc/dddlens/ssh/known_hosts");
        assertThat(env.get("JAVA_TOOL_OPTIONS")).contains("-Djavax.net.ssl.trustStore=/var/run/dddlens/ca/cacerts");
        assertThat(container.path("volumeMounts").findValuesAsText("mountPath")).contains(
            "/home/dddlens/.m2/settings.xml", "/etc/dddlens/git", "/etc/dddlens/ssh", "/etc/dddlens/helm",
            "/var/run/dddlens/ca", "/etc/dddlens/configurations", "/opt/tools");
        assertThat(pod.path("volumes").findValuesAsText("secretName")).contains("dddlens-maven", "dddlens-git",
            "dddlens-ssh", "dddlens-helm", "dddlens-ca");
        final JsonNode init = pod.path("initContainers").get(0);
        assertThat(init.path("name").asText()).isEqualTo("certificates");
        assertThat(init.path("args").get(0).asText()).contains("keytool -importcert");
        assertThat(init.path("securityContext").path("readOnlyRootFilesystem").asBoolean()).isTrue();
        assertThat(documents).filteredOn(document -> document.path("metadata").path("name").asText()
            .endsWith("-configurations")).singleElement().satisfies(map -> assertThat(map.path("data")
                .path("shop.yaml").asText()).contains("basePackage: com.example.shop"));
    }

    @Test
    @DisplayName("keeps the pod lean without values for an isolated network")
    void shouldStayLeanWithoutIsolatedNetworkValues() throws IOException {
        final JsonNode pod = render("values.yaml").stream().filter(document -> "Deployment".equals(document
            .path("kind").asText())).findFirst().orElseThrow().path("spec").path("template").path("spec");

        assertThat(pod.has("initContainers")).isFalse();
        assertThat(pod.path("containers").get(0).path("env").findValuesAsText("name"))
            .containsExactly("HOME", "DDDLENS_HOME", "XDG_CACHE_HOME", "HELM_REPOSITORY_CACHE",
                "JAVA_TOOL_OPTIONS");
    }
}
