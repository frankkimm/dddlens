package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.AdapterType;
import de.kimmlingen.dddlens.domain.adapter.Direction;
import de.kimmlingen.dddlens.domain.adapter.ForeignKey;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo.ServiceCall;
import de.kimmlingen.dddlens.domain.adapter.MapperInfo;
import de.kimmlingen.dddlens.domain.adapter.MapperInfo.TypeMapping;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.Operation.Parameter;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.MapperUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ModelUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.RepositoryUse;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.CollectionTable;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EmbeddedKey;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EntityMember;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.MemberKind;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Section adapters of the model export")
class AdaptersExportTest {

    private static final String BASE = "com.example.";
    private static final TypeRef RESOURCE = TypeRef.of(BASE + "adapter.in.OrderResource");
    private static final TypeRef API = TypeRef.of(BASE + "api.OrdersApi");
    private static final TypeRef USE_CASE = TypeRef.of(BASE + "application.PlaceOrderUseCase");
    private static final TypeRef ADAPTER = TypeRef.of(BASE + "adapter.out.OrderAdapter");
    private static final TypeRef PORT = TypeRef.of(BASE + "application.OrderPort");
    private static final TypeRef CLIENT = TypeRef.of(BASE + "adapter.out.CatalogClient");
    private static final TypeRef ARTICLE = TypeRef.of(BASE + "adapter.out.Article");
    private static final TypeRef REPOSITORY = TypeRef.of(BASE + "adapter.out.OrderJpaRepository");
    private static final TypeRef NATIVE = TypeRef.of(BASE + "adapter.out.NativeRepository");
    private static final TypeRef ENTITY = TypeRef.of(BASE + "adapter.out.OrderEntity");
    private static final TypeRef KEY = TypeRef.of(BASE + "adapter.out.OrderKey");
    private static final TypeRef MAPPER = TypeRef.of(BASE + "adapter.out.OrderMapper");
    private static final TypeRef ORDER = TypeRef.of(BASE + "domain.Order");

    private final ModelExportAdapter adapter = new ModelExportAdapter();

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    @DisplayName("is the last field of the document and lists inbound and outbound adapters with their interfaces")
    void shouldExportAdapters() throws Exception {
        final JsonNode document = mapper.readTree(export(model(adapters())));
        final JsonNode section = document.get("adapters");

        assertThat(document.fieldNames()).toIterable().last().isEqualTo("adapters");
        assertThat(document.get("formatVersion").asInt()).isEqualTo(1);
        assertThat(section.fieldNames()).toIterable()
            .containsExactly("inbound", "outbound", "persistence", "mappings");
        final JsonNode inbound = section.get("inbound").get(0);
        assertThat(inbound.get("type").asText()).isEqualTo(RESOURCE.qualifiedName());
        assertThat(inbound.get("apis").get(0).get("operations").get(0).toString()).isEqualTo(
            "{\"name\":\"find\",\"returnType\":\"Article\",\"parameters\":[{\"name\":\"id\",\"type\":\"String\"},"
                + "{\"name\":null,\"type\":\"Filter\"}]}");
        assertThat(inbound.get("apis").get(1).get("operations")).as("interface missing on the class path").isEmpty();
        assertThat(inbound.get("services").get(0).asText()).isEqualTo(USE_CASE.qualifiedName());
        assertThat(inbound.get("requestModels").get(0).asText()).isEqualTo(ARTICLE.qualifiedName());
        assertThat(inbound.get("mappers").get(0).asText()).isEqualTo(MAPPER.qualifiedName());
        final JsonNode outbound = section.get("outbound").get(0);
        assertThat(outbound.get("ports").get(0).asText()).isEqualTo(PORT.qualifiedName());
        assertThat(outbound.get("clients").get(0).get("type").asText()).isEqualTo(CLIENT.qualifiedName());
        assertThat(outbound.get("clients").get(0).get("requestModels")).isEmpty();
        assertThat(outbound.get("clients").get(0).get("responseModels").get(0).asText())
            .isEqualTo(ARTICLE.qualifiedName());
        assertThat(outbound.get("repositories").get(0).get("manages").asText()).isEqualTo(ENTITY.qualifiedName());
        assertThat(outbound.get("repositories").get(1).get("manages").isNull()).isTrue();
        assertThat(outbound.get("mappers").get(0).asText()).isEqualTo(MAPPER.qualifiedName());
        assertThat(outbound.get("entities").get(0).asText()).isEqualTo(ENTITY.qualifiedName());
    }

    @Test
    @DisplayName("lists persistence types with tables, keys and collection tables, foreign keys and mappings")
    void shouldExportPersistenceAndMappings() throws Exception {
        final JsonNode section = mapper.readTree(export(model(adapters()))).get("adapters");

        final JsonNode entity = section.get("persistence").get("entities").get(0);
        assertThat(entity.get("table").asText()).isEqualTo("orders");
        assertThat(entity.get("members").findValuesAsText("kind")).containsExactly("EMBEDDED_KEY", "COLLECTION");
        assertThat(entity.get("members").get(0).get("column").isNull()).isTrue();
        assertThat(entity.get("embeddedKeys").get(0).get("field").asText()).isEqualTo("key");
        assertThat(entity.get("embeddedKeys").get(0).get("columns").get(0).get("column").asText())
            .isEqualTo("order_number");
        assertThat(entity.get("collectionTables").get(0).get("table").asText()).isEqualTo("order_tags");
        assertThat(entity.get("collectionTables").get(0).get("joinColumn").isNull()).isTrue();
        assertThat(section.get("persistence").get("foreignKeys").get(0).toString()).isEqualTo(
            "{\"name\":\"fk_line_order\",\"baseTable\":\"order_line\",\"baseColumns\":\"order_id\","
                + "\"referencedTable\":\"orders\",\"referencedColumns\":\"id\"}");
        assertThat(section.get("mappings").get(0).toString()).isEqualTo("{\"mapper\":\"" + MAPPER.qualifiedName()
            + "\",\"source\":\"" + ORDER.qualifiedName() + "\",\"target\":\"" + ENTITY.qualifiedName() + "\"}");
    }

    @Test
    @DisplayName("is left out for a model without adapters and is byte-identical in two exports")
    void shouldBeOptionalAndDeterministic() throws Exception {
        final String first = export(model(adapters()));
        final String second = new ModelExportAdapter().export(model(adapters()), environment()).content();

        assertThat(second).isEqualTo(first);
        assertThat(mapper.readTree(export(model(AdapterModel.empty()))).has("adapters")).isFalse();
        assertThat(export(model(AdapterModel.empty()))).doesNotContain("adapters");
    }

    @Test
    @DisplayName("adds HTTP method and path to operations that declare them, with the own path of the adapter")
    void shouldExportHttpEndpoints() throws Exception {
        final Operation get = new Operation("get", "Article", List.of(),
            new HttpEndpoint("GET", "/articles", "/{id}"));
        final AdapterModel adapters = new AdapterModel(null,
            List.of(new AdapterType(API, "OrdersApi", true, false, false, false, null, null, List.of(get))),
            List.of(new InboundAdapterInfo(RESOURCE, List.of(API), null, null, null, "/internal/articles")),
            List.of(new OutboundAdapterInfo(ADAPTER, false, List.of(PORT),
                List.of(new ClientUse(CLIENT, List.of(get), null)), null)),
            null, null, null);

        final JsonNode section = mapper.readTree(export(model(adapters))).get("adapters");

        assertThat(section.get("inbound").get(0).get("apis").get(0).get("operations").get(0).get("http").toString())
            .isEqualTo("{\"method\":\"GET\",\"path\":\"/internal/articles/{id}\"}");
        assertThat(section.get("outbound").get(0).get("clients").get(0).get("operations").get(0).get("http")
            .toString()).isEqualTo("{\"method\":\"GET\",\"path\":\"/articles/{id}\"}");
    }

    private String export(final ArchitectureModel model) {
        return adapter.export(model, environment()).content();
    }

    private static RenderingEnvironment environment() {
        return new RenderingEnvironment(new DddlensConfiguration(1, "com.example", null, null, null, null, null,
            null, null, null), new AnalysisInput(null, null), Path.of("enhanced"));
    }

    private static ArchitectureModel model(final AdapterModel adapters) {
        return new ArchitectureModel(new TreeMap<>(), new TreeMap<>(), null, null, null, adapters);
    }

    private static AdapterModel adapters() {
        final Operation find = new Operation("find", "Article", List.of(new Parameter("id", "String", true),
            new Parameter(null, "Filter", false)));
        return new AdapterModel(null,
            List.of(new AdapterType(API, "OrdersApi", true, false, false, false, null, null, List.of(find))),
            List.of(new InboundAdapterInfo(RESOURCE, List.of(API, TypeRef.of(BASE + "api.MissingApi")),
                List.of(new ServiceCall(USE_CASE, null)), List.of(ARTICLE), List.of(MAPPER))),
            List.of(new OutboundAdapterInfo(ADAPTER, false, List.of(PORT),
                List.of(new ClientUse(CLIENT, List.of(find), List.of(new ModelUse(ARTICLE, Direction.OUTPUT))),
                    new RepositoryUse(REPOSITORY, ENTITY, List.of(ENTITY)),
                    new RepositoryUse(NATIVE, null, null),
                    new MapperUse(MAPPER)), List.of(ENTITY))),
            List.of(new PersistenceEntity(ENTITY, "OrderEntity", "orders", true,
                List.of(new EntityMember("key", "OrderKey", MemberKind.EMBEDDED_KEY, null),
                    new EntityMember("tags", "Set<String>", MemberKind.COLLECTION, "order_tags")),
                List.of(new EmbeddedKey(KEY, "OrderKey", "key",
                        List.of(new EntityMember("number", "long", MemberKind.COLUMN, "order_number"))),
                    new CollectionTable("order_tags", "tags", null, "tag", "String")))),
            List.of(new ForeignKey("fk_line_order", "order_line", "order_id", "orders", "id")),
            List.of(new MapperInfo(MAPPER, "OrderMapper", null, List.of(new TypeMapping(ORDER, ENTITY)))));
    }
}
