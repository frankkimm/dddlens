package de.kimmlingen.dddlens.domain.deployment;

import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.source.SourceLocation;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigurationFlowTest {

    /** Names as MicroProfile Config looks them up, in short: the key in capitals with underscores. */
    private static final ConfigurationFlow FLOW = new ConfigurationFlow(key -> List.of(key.replaceAll(
        "[^A-Za-z0-9]", "_").toUpperCase(Locale.ROOT)));

    private static final Delivery.ValuesSource CHART_VALUES = new Delivery.ValuesSource("https://git.example.com/c",
        "main", "abc", "charts/shipping/values.yaml", true);

    private static final Delivery.ValuesSource ENVIRONMENT_VALUES = new Delivery.ValuesSource(
        "https://git.example.com/d", "main", "def", "env/test/values.yaml", true);

    private static final Map<String, List<String>> FILES = Map.of(
        "charts/shipping/values.yaml", List.of("image: shipping", "queue: shipments", "extraEnv:",
            "  - name: REGION", "    value: eu"),
        "env/test/values.yaml", List.of("queue: shipments-test"));

    private static Resource workload(final String application, final ResourceConcept.EnvironmentEntry... entries) {
        return new Resource("Deployment", "apps", "shipping", "shop", null, null, null,
            new ResourceConcept.Workload(new ImageRef(null, "shipping", "1", null), 1, null, null, null,
                List.of(entries), List.of("ConfigMap/all", "Secret/vault"), null, false), application);
    }

    private static Delivery delivery(final String environment, final Resource... resources) {
        return new Delivery("shipping-" + environment, new Delivery.ChartSource("https://git.example.com/c", null,
            "main", "abc", "charts/shipping", "", "", ""), List.of(CHART_VALUES, ENVIRONMENT_VALUES,
                new Delivery.ValuesSource("https://git.example.com/d", "main", "", "missing.yaml", false)), "shop",
            environment, null, List.of("shipping"), Delivery.Rendering.RENDERED, null, List.of(resources));
    }

    private static Resource configuration(final String name, final Map<String, String> keys) {
        return new Resource("ConfigMap", "", name, "shop", null, null, null, new ResourceConcept.ConfigSource(keys),
            null);
    }

    private static Resource secret(final String name, final String... keys) {
        return new Resource("Secret", "", name, "shop", null, null, null, new ResourceConcept.SecretRef(
            List.of(keys), null), null);
    }

    private static ConfigurationFlow.Result flow(final ConfigurationValue setting, final Delivery... deliveries) {
        return FLOW.flow("shipping", List.of(new ConfigurationFlow.Property(setting, List.of("shipments"))),
            List.of(deliveries), source -> FILES.getOrDefault(source.path(), List.of()));
    }

    @Test
    @DisplayName("names the entries of the templates the value passes: the variable and the key of the configuration")
    void shouldNameTheEntriesOfTheTemplates() {
        final Map<String, List<String>> files = Map.of(
            "charts/shipping/templates/deployment.yaml", List.of("apiVersion: apps/v1", "kind: Deployment",
                "spec:", "  env:", "    - name: OTHER", "      value: x", "    - name: QUEUE", "      valueFrom:",
                "---", "kind: Service", "    - name: QUEUE"),
            "charts/shipping/templates/configmap.yaml", List.of("apiVersion: v1", "kind: ConfigMap", "data:",
                "  queue: {{ .Values.queue }}"));
        final Resource workload = workload(null, new ResourceConcept.EnvironmentEntry("QUEUE", null, null,
            new ResourceConcept.KeyRef("shipping", "queue")));
        final Resource placedWorkload = new Resource(workload.kind(), workload.apiGroup(), workload.name(),
            workload.namespace(), null, null, "templates/deployment.yaml", workload.concept(), null).at(2);
        final Resource placedConfiguration = new Resource("ConfigMap", "", "shipping", "shop", null, null,
            "templates/configmap.yaml", new ResourceConcept.ConfigSource(Map.of("queue", "shipments-test")), null)
            .at(2);

        final ConfigurationFlow.Result result = FLOW.flow("shipping", List.of(new ConfigurationFlow.Property(
            new ConfigurationValue("shipments.queue", Map.of("prod", "${QUEUE}"), Map.of("prod",
                "src/main/resources/application.yaml:9")), List.of())), List.of(delivery("test", placedWorkload,
                    placedConfiguration)), source -> files.getOrDefault(source.path(), FILES.getOrDefault(
                        source.path(), List.of())));

        assertThat(result.values().getFirst().values()).singleElement().satisfies(value -> {
            assertThat(value.place()).isEqualTo("src/main/resources/application.yaml:9");
            // the line of the variable in its workload, not the one of the next document; the key of the ConfigMap
            assertThat(value.entries()).extracting(SourceLocation::place).containsExactly(
                "charts/shipping/templates/deployment.yaml:7 @ main",
                "charts/shipping/templates/configmap.yaml:4 @ main");
        });
    }

    @Test
    @DisplayName("follows a placeholder to a variable read from a configuration, with the lines of the values")
    void shouldFollowAPlaceholderToAConfiguration() {
        final ConfigurationFlow.Result result = flow(new ConfigurationValue("shipments.queue",
            Map.of("dev", "dev.shipments", "prod", "${QUEUE}"), Map.of("prod", "application.yaml:9")),
            delivery("test", workload(null,
                new ResourceConcept.EnvironmentEntry("QUEUE", null, null, new ResourceConcept.KeyRef("shipping",
                    "queue"))), configuration("shipping", Map.of("queue", "shipments-test"))));

        assertThat(result.findings()).isEmpty();
        final PropertyValues values = result.values().getFirst();
        assertThat(values.channels()).containsExactly("shipments");
        assertThat(values.values()).singleElement().satisfies(value -> {
            assertThat(value.environment()).isEqualTo("test");
            assertThat(value.profile()).isEqualTo("prod");
            assertThat(value.value()).isEqualTo("shipments-test");
            assertThat(value.source()).isEqualTo(PropertyValues.Source.CONFIGURATION);
            assertThat(value.variable()).isEqualTo("QUEUE");
            assertThat(value.holder()).isEqualTo("ConfigMap/shipping queue");
            assertThat(value.place()).isEqualTo("application.yaml:9");
            // the chart sets it first, the file of the environment last, so that one wins
            assertThat(value.origins()).extracting(SourceLocation::place).containsExactly(
                "charts/shipping/values.yaml:2 @ main", "env/test/values.yaml:1 @ main");
        });
    }

    @Test
    @DisplayName("prefers a variable named after the key and takes the profile the workload chooses")
    void shouldPreferTheVariableOfTheKeyAndTheChosenProfile() {
        final ConfigurationValue setting = new ConfigurationValue("region", Map.of("", "none", "dev", "dev-region"));
        final PropertyValues.EnvironmentValue direct = flow(setting, delivery("test", workload("shipping",
            new ResourceConcept.EnvironmentEntry("REGION", "eu", null, null)))).values().getFirst().values()
            .getFirst();
        assertThat(direct.source()).isEqualTo(PropertyValues.Source.VARIABLE);
        assertThat(direct.value()).isEqualTo("eu");
        assertThat(direct.origins()).extracting(SourceLocation::line).containsExactly(4);

        final PropertyValues.EnvironmentValue chosen = flow(setting, delivery("dev", workload(null,
            new ResourceConcept.EnvironmentEntry("QUARKUS_PROFILE", "dev,extra", null, null)))).values().getFirst()
            .values().getFirst();
        assertThat(chosen.profile()).isEqualTo("dev");
        assertThat(chosen.source()).isEqualTo(PropertyValues.Source.FILE);
        assertThat(chosen.value()).isEqualTo("dev-region");
    }

    @Test
    @DisplayName("names only the secret and its key, also for keys of a whole secret or configuration")
    void shouldNameOnlyTheSecret() {
        final ConfigurationFlow.Result fromEntry = flow(new ConfigurationValue("db.password", Map.of("",
            "${DB_PASSWORD}")), delivery("test", workload(null, new ResourceConcept.EnvironmentEntry("DB_PASSWORD",
                null, new ResourceConcept.KeyRef("db", "password"), null))));
        assertThat(fromEntry.values().getFirst().values().getFirst()).satisfies(value -> {
            assertThat(value.source()).isEqualTo(PropertyValues.Source.SECRET);
            assertThat(value.value()).isNull();
            assertThat(value.holder()).isEqualTo("Secret/db password");
            assertThat(value.origins()).isEmpty();
        });

        final PropertyValues.EnvironmentValue fromAll = flow(new ConfigurationValue("token", Map.of("",
            "${TOKEN}")), delivery("test", workload(null), secret("vault", "TOKEN"))).values().getFirst().values()
            .getFirst();
        assertThat(fromAll.holder()).isEqualTo("Secret/vault TOKEN");

        final PropertyValues.EnvironmentValue fromConfiguration = flow(new ConfigurationValue("mode", Map.of("",
            "${MODE}")), delivery("test", workload(null), configuration("all", Map.of("MODE", "fast"))))
            .values().getFirst().values().getFirst();
        assertThat(fromConfiguration.source()).isEqualTo(PropertyValues.Source.CONFIGURATION);
        assertThat(fromConfiguration.value()).isEqualTo("fast");
    }

    @Test
    @DisplayName("reports a property without value and keeps defaults and values around placeholders")
    void shouldReportAPropertyWithoutValue() {
        final ConfigurationFlow.Result missing = flow(new ConfigurationValue("orders.topic", Map.of("",
            "${TOPIC}")), delivery("test", workload(null)), delivery("prod", workload(null)));
        assertThat(missing.values().getFirst().values()).extracting(PropertyValues.EnvironmentValue::source)
            .containsExactly(PropertyValues.Source.NONE, PropertyValues.Source.NONE);
        assertThat(missing.findings()).hasSize(2).allSatisfy(finding -> {
            assertThat(finding.category()).isEqualTo(SystemFinding.Category.PROPERTY_WITHOUT_VALUE);
            assertThat(finding.message()).contains("orders.topic");
        });
        assertThat(flow(ConfigurationValue.of("unknown"), delivery("test", workload(null))).findings()).hasSize(1);

        assertThat(flow(new ConfigurationValue("orders.topic", Map.of("", "${TOPIC:orders}")), delivery("test",
            workload(null))).values().getFirst().values().getFirst().value()).isEqualTo("orders");
        assertThat(flow(new ConfigurationValue("orders.topic", Map.of("", "${STAGE}.orders.${REST}")),
            delivery("test", workload(null, new ResourceConcept.EnvironmentEntry("STAGE", "test", null, null))))
            .values().getFirst().values().getFirst().value()).isEqualTo("test.orders.${REST}");
    }

    @Test
    @DisplayName("takes the default of the code when nothing sets the key, and names the places that read it")
    void shouldTakeTheDefaultOfTheCode() {
        final ConfigurationFlow.Result result = FLOW.flow("shipping", List.of(new ConfigurationFlow.Property(
            ConfigurationValue.of("carrier.timeout"), List.of(), List.of("com.example.CarrierClient#timeout"), "5s"),
            new ConfigurationFlow.Property(ConfigurationValue.of("carrier.url"), List.of(),
                List.of("com.example.CarrierClient#<init>(url)"), null)),
            List.of(delivery("test", workload(null))), source -> List.of());

        assertThat(result.values()).extracting(PropertyValues::key, values -> values.values().getFirst().source(),
            values -> values.values().getFirst().value(), PropertyValues::readers).containsExactly(
                org.assertj.core.groups.Tuple.tuple("carrier.timeout", PropertyValues.Source.DEFAULT, "5s",
                    List.of("com.example.CarrierClient#timeout")),
                org.assertj.core.groups.Tuple.tuple("carrier.url", PropertyValues.Source.NONE, null,
                    List.of("com.example.CarrierClient#<init>(url)")));
        assertThat(result.findings()).singleElement().satisfies(finding -> assertThat(finding.message())
            .contains("carrier.url"));
    }

    @Test
    @DisplayName("leaves out deliveries of other applications, of other resources and those not rendered")
    void shouldLeaveOutOtherDeliveries() {
        final Delivery other = new Delivery("order-test", new Delivery.ChartSource("r", null, "main", "", "c", "",
            "", ""), null, "shop", "test", null, List.of("order"), Delivery.Rendering.RENDERED, null, List.of());
        final Delivery broken = new Delivery("shipping-prod", new Delivery.ChartSource("r", null, "main", "", "c",
            "", "", ""), null, "shop", "prod", null, List.of("shipping"), Delivery.Rendering.NOT_RENDERED, null,
            null);
        final ConfigurationFlow.Result result = flow(new ConfigurationValue("region", Map.of("", "${REGION}")),
            other, broken, delivery("test", workload("order", new ResourceConcept.EnvironmentEntry("REGION", "eu",
                null, null)), new Resource("Service", "", "shipping", "shop", null, null, null, null, null)));
        assertThat(result.values().getFirst().values()).singleElement().extracting(
            PropertyValues.EnvironmentValue::source).isEqualTo(PropertyValues.Source.NONE);
    }
}
