package de.kimmlingen.dddlens.application.service;

import de.kimmlingen.dddlens.application.model.AnalysisInput;
import de.kimmlingen.dddlens.application.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.port.out.AdapterSourcePort;
import de.kimmlingen.dddlens.application.port.out.SchemaPort;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.ForeignKey;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.List;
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
    @DisplayName("reads no schema when outbound adapters are not configured")
    void shouldSkipSchemaWithoutOutboundAdapters() {
        final ArchitectureModel result = service.enrich(model, configuration(
            new DddlensConfiguration.AdaptersConfig(null, "adapter.in..", null, null, null, "db/changelog", null)),
            INPUT);

        assertThat(result.adapters().inbound()).hasSize(1);
        assertThat(result.adapters().foreignKeys()).isEmpty();
        assertThat(calls).containsExactly("adapters");
    }

    private static DddlensConfiguration configuration(final DddlensConfiguration.AdaptersConfig adapters) {
        return new DddlensConfiguration(1, "com.example", null, null, null, null, null, adapters, null, null);
    }
}
