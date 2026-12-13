package de.kimmlingen.dddlens.application.adaptermodel.service;

import de.kimmlingen.dddlens.application.adaptermodel.port.out.AdapterSourcePort;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.ApplicationSettingsPort;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.SchemaPort;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.adapter.ForeignKey;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AdapterModelService")
class AdapterModelServiceTest {

    private static final TypeRef RESOURCE = TypeRef.of("com.example.adapter.in.OrderResource");

    private static final ForeignKey KEY = new ForeignKey("fk", "order_line", "order_id", "orders", "id");

    private static final AnalysisInput INPUT = new AnalysisInput(null, null);

    private final List<String> calls = new ArrayList<>();

    private final AdapterSourcePort source = (model, configuration, input) -> {
        calls.add("adapters");
        return new AdapterModel(null, null,
            List.of(new InboundAdapterInfo(RESOURCE, null, null, null, null)), null, null, null, null);
    };

    private final SchemaPort schema = (input, directory) -> {
        calls.add("schema:" + directory);
        return List.of(KEY);
    };

    private final AdapterModelService service = new AdapterModelService(source, schema);

    private final ArchitectureModel model = new ArchitectureModel(new TreeMap<>(), new TreeMap<>(), null, null,
        null);

    @Test
    @DisplayName("reads the interfaces of the system but no schema without a section adapters")
    void shouldReadInterfacesWithoutAdaptersSection() {
        final ArchitectureModel result = service.enrich(model, configuration(null), INPUT);

        assertThat(result.adapters().inbound()).extracting(InboundAdapterInfo::type).containsExactly(RESOURCE);
        assertThat(calls).containsExactly("adapters");
    }

    @Test
    @DisplayName("adds the adapters read from the code and the foreign keys of the schema")
    void shouldAddAdaptersAndForeignKeys() {
        final ArchitectureModel result = service.enrich(model, configuration(
            new DddlensConfiguration.AdaptersConfig(null, "adapter.in..", null, "adapter.out..",
                "application.port.out..", "db/changelog", null)), INPUT);

        assertThat(result.adapters().inbound()).extracting(InboundAdapterInfo::type).containsExactly(RESOURCE);
        assertThat(result.adapters().foreignKeys()).containsExactly(KEY);
        assertThat(calls).containsExactly("adapters", "schema:db/changelog");
        assertThat(model.adapters().isEmpty()).as("the given model is not changed").isTrue();
    }

    @Test
    @DisplayName("reports entries of the adapter groups, class names and package patterns, that place no outbound adapter")
    void shouldReportGroupEntriesWithoutAdapter() {
        final TypeRef sender = TypeRef.of("com.example.adapter.out.messaging.EventSender");
        final TypeRef helper = TypeRef.of("com.example.adapter.out.jpa.Helper");
        final AdapterSourcePort outbound = (m, configuration, input) -> new AdapterModel(
            new java.util.TreeSet<>(List.of(sender, helper)), null, null,
            List.of(new de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo(sender, false, List.of(), List.of(),
                List.of())), null, null, null);
        final ArchitectureModel result = new AdapterModelService(outbound, schema).enrich(model, configuration(
            new DddlensConfiguration.AdaptersConfig(null, null, null, null, null, null, Map.of("Events",
                List.of("adapter.out.messaging..", "adapter.out.jpa..", "adapter.out.jpa.Helper",
                    "adapter.out.Missing")))), INPUT);

        assertThat(result.findings()).extracting(finding -> finding.message())
            .containsExactlyInAnyOrder(
                "DDDLENS-104 adapters.out.groups.Events[adapter.out.jpa..] (outbound adapter) matches no type.",
                "DDDLENS-104 adapters.out.groups.Events[adapter.out.jpa.Helper] (outbound adapter) matches no type.",
                "DDDLENS-104 adapters.out.groups.Events[adapter.out.Missing] (outbound adapter) matches no type.");
    }

    @Test
    @DisplayName("resolves a package pattern to the known types below it, a class name to its type")
    void shouldResolvePackagePatterns() {
        final DddlensConfiguration configuration = configuration(null);
        final List<TypeRef> known = List.of(TypeRef.of("com.example.adapter.out.messaging.EventSender"),
            TypeRef.of("com.example.adapter.out.messaging.payload.Mapper"), TypeRef.of("com.example.domain.Order"));

        assertThat(configuration.resolveTypes("adapter.out.messaging..", known)).extracting(TypeRef::simpleName)
            .containsExactly("EventSender", "Mapper");
        assertThat(configuration.resolveTypes("domain.Order", known)).extracting(TypeRef::simpleName)
            .containsExactly("Order");
        assertThat(configuration.resolveTypes("adapter.in..", known)).isEmpty();
    }

    @Test
    @DisplayName("reads no schema when outbound adapters are not configured")
    void shouldSkipSchemaWithoutOutboundAdapters() {
        final ArchitectureModel result = service.enrich(model, configuration(
            new DddlensConfiguration.AdaptersConfig(null, "adapter.in..", null, null, null, "db/changelog", null)),
            INPUT);

        assertThat(result.adapters().inbound()).hasSize(1);
        assertThat(result.adapters().foreignKeys()).isEmpty();
        assertThat(calls).containsExactly("adapters");
    }

    @Test
    @DisplayName("gives channels named by a configuration key the values of the configuration files")
    void shouldAddValuesOfConfigurationKeys() {
        final TypeRef sender = TypeRef.of("com.example.adapter.out.EventSender");
        final MessageChannel configured = MessageChannel.configured(new ConfigurationValue("events.address",
            Map.of("", "fallback")), MessageChannel.Technology.ofLabel("jms"), MessageChannel.Flow.OUT, sender, "send");
        final MessageChannel constant = new MessageChannel("audit", MessageChannel.Technology.ofLabel("jms"),
            MessageChannel.Flow.OUT, sender, "audit");
        final AdapterSourcePort channels = (m, configuration, input) -> new AdapterModel(null, null, null, null, null,
            null, null, null, List.of(configured, constant), null, null);
        final ApplicationSettingsPort settings = input -> {
            calls.add("settings");
            return Map.of("events.address", new ConfigurationValue("events.address",
                Map.of("dev", "events", "", "${EVENTS}")));
        };

        final ArchitectureModel result = new AdapterModelService(channels, schema, settings)
            .enrich(model, configuration(null), INPUT);

        assertThat(result.adapters().channels()).filteredOn(channel -> "events.address".equals(channel.name()))
            .singleElement().satisfies(channel -> assertThat(channel.configuration().values())
                .containsExactly(Map.entry("", "${EVENTS}"), Map.entry("dev", "events")));
        assertThat(result.adapters().channels()).filteredOn(channel -> "audit".equals(channel.name()))
            .singleElement().satisfies(channel -> assertThat(channel.configuration()).isNull());
        assertThat(calls).containsExactly("settings");
    }

    @Test
    @DisplayName("reads the configuration files once, also when no channel is named by a key")
    void shouldReadConfigurationOnce() {
        final ApplicationSettingsPort settings = input -> {
            calls.add("settings");
            return Map.of();
        };

        new AdapterModelService(source, schema, settings).enrich(model, configuration(null), INPUT);

        assertThat(calls).containsExactly("adapters", "settings");
    }

    private static DddlensConfiguration configuration(final DddlensConfiguration.AdaptersConfig adapters) {
        return new DddlensConfiguration(1, "com.example", null, null, null, null, null, adapters, null, null);
    }
}
