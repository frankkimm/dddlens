package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.diff.ModelDiffService;
import de.kimmlingen.dddlens.domain.export.ExportedEdges;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedRole;
import de.kimmlingen.dddlens.domain.export.ExportedType;
import de.kimmlingen.dddlens.domain.export.ExportedViews;
import de.kimmlingen.dddlens.domain.model.CodeFacts;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("ModelExportReaderAdapter")
class ModelExportReaderAdapterTest {

    private final ModelExportReaderAdapter reader = new ModelExportReaderAdapter();

    static String resource(final String name) {
        try (InputStream in = ModelExportReaderAdapterTest.class.getResourceAsStream("/exports/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (final IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName("reads parts, use cases with endpoints and continuations, paths of handovers and modules")
    void shouldReadTheViews() {
        final ExportedModel model = reader.read(resource("with-views.json"), "views");

        final ExportedViews views = model.views();
        assertThat(views.partitionKind()).isEqualTo("bounded-context");
        assertThat(views.partitions()).extracting(ExportedViews.Partition::name, ExportedViews.Partition::kind,
            ExportedViews.Partition::classification).containsExactly(tuple("Ordering", "REGULAR", "core"),
                tuple("Shared", "COMMON", null));
        assertThat(views.partitions().getFirst().uses()).containsExactly(
            new ExportedViews.PartitionUse("Shared", null, false, 2));
        assertThat(views.partOf("com.example.shop.domain.order.Order")).isEqualTo("Ordering");
        assertThat(views.partOf("com.example.shop.domain.Money")).isNull();
        final ExportedViews.UseCase useCase = views.useCases().getFirst();
        assertThat(useCase.entry()).isEqualTo("com.example.shop.application.port.in.PlaceOrderUseCase");
        assertThat(useCase.kind()).isEqualTo("WRITE");
        assertThat(useCase.operations()).containsExactly("POST /orders");
        assertThat(useCase.participants()).extracting(ExportedViews.Participant::layer, ExportedViews.Participant::part)
            .containsExactly(tuple("INBOUND_ADAPTER", null), tuple("DOMAIN", "Ordering"));
        assertThat(useCase.endpoints()).containsExactly(new ExportedViews.Endpoint("TABLE", "orders", null, "WRITE"),
            new ExportedViews.Endpoint("CHANNEL", "orders.placed", "JMS", "SEND"));
        assertThat(useCase.openEnds()).containsExactly(
            new ExportedViews.OpenEnd("com.example.shop.application.OrderMapper", "NO_ROLE"));
        assertThat(useCase.continuations()).containsExactly(new ExportedViews.Continuation("billing", "orders.placed",
            "ASYNCHRONOUS", List.of("com.example.billing.OrderPlacedListener")));
        assertThat(views.modules()).extracting(ExportedViews.Module::name, ExportedViews.Module::layer,
            ExportedViews.Module::configured).containsExactly(tuple("shop-domain", "DOMAIN", false),
                tuple("shop-boot", "CONFIGURATION", true));
        assertThat(views.moduleDependencies()).containsExactly(
            new ExportedViews.ModuleDependency("shop-boot", "shop-domain", "compile", "OK"));
        assertThat(views.handoverPaths()).singleElement().satisfies(path -> {
            assertThat(path.channel()).isEqualTo("orders.placed");
            assertThat(path.triggers()).containsExactly("com.example.shop.application.port.in.PlaceOrderUseCase");
            assertThat(path.handovers()).extracting(ExportedViews.Handover::table).containsExactly("outbox");
            assertThat(path.messageTypes()).containsExactly("com.example.shop.api.OrderPlacedDto");
        });
        assertThat(reader.read(resource("current.json"), "plain").views().useCases()).isEmpty();
    }

    @Test
    @DisplayName("reads a current export completely")
    void shouldReadCurrentExport() throws IOException {
        final String json = resource("current.json");
        final JsonNode tree = new ObjectMapper().readTree(json);

        final ExportedModel model = reader.read(json, "current");

        assertThat(model.label()).isEqualTo("current");
        assertThat(model.formatVersion()).isOne();
        assertThat(model.generatorVersion()).isEqualTo("0.1.0");
        assertThat(model.language()).isEqualTo("en");
        assertThat(model.application().basePackage()).isEqualTo("com.example.shop");
        assertThat(model.application().scope()).containsExactly("domain..", "application..");
        assertThat(model.application().code()).isEqualTo(new CodeFacts(12, 840,
            List.of(new CodeFacts.SourceFile("com.example.shop.domain.Order", 120))));
        assertThat(model.types()).hasSize(tree.get("types").size());
        assertThat(model.relations()).hasSize(tree.get("relations").size());
        assertThat(model.findings()).hasSize(tree.get("findings").size());
        final ExportedType adapter = model.type("com.example.shop.adapter.out.persistence.OrderPersistenceAdapter")
            .orElseThrow();
        assertThat(adapter.layer()).isEqualTo("Outbound adapter");
        assertThat(adapter.layerAbbreviation()).isEqualTo("a.out");
        assertThat(adapter.module()).isEqualTo("order-adapters");
        final ExportedRole role = adapter.roles().getFirst();
        assertThat(role.sourceKind()).isEqualTo("HEURISTIC");
        assertThat(role.details()).containsEntry("readsFrom", "com.example.shop.domain.Order");
        final ExportedEdges edges = model.edges();
        assertThat(edges.inbound()).hasSize(tree.at("/adapters/inbound").size());
        assertThat(edges.outbound()).hasSize(tree.at("/adapters/outbound").size());
        assertThat(edges.persistenceTypes()).hasSize(tree.at("/adapters/persistence/entities").size());
        assertThat(edges.mappings()).hasSize(tree.at("/adapters/mappings").size());
        assertThat(edges.inbound()).flatExtracting(ExportedEdges.Inbound::apis)
            .flatExtracting(ExportedEdges.Interface::operations).anySatisfy(operation ->
                assertThat(operation.httpMethod()).isNotNull());
        assertThat(model.edgesKnown()).isTrue();
        assertThat(model.placementKnown()).isTrue();
    }

    @Test
    @DisplayName("reads an export without adapters section and without placement and generator")
    void shouldReadOlderExports() {
        final ExportedModel withoutAdapters = reader.read(resource("without-adapters.json"), "old");
        final ExportedModel withoutPlacement = reader.read(resource("without-placement.json"), "older");

        assertThat(withoutAdapters.edges()).isNull();
        assertThat(withoutAdapters.edgesKnown()).isFalse();
        assertThat(withoutAdapters.generatorVersion()).isNull();
        assertThat(withoutPlacement.edges()).isNotNull();
        assertThat(withoutPlacement.types()).noneMatch(ExportedType::hasPlacement);
        assertThat(withoutPlacement.placementKnown()).isFalse();
    }

    @Test
    @DisplayName("tolerates unknown fields and unknown roles and reads a revision if present")
    void shouldTolerateUnknownFieldsAndValues() {
        final ExportedModel model = reader.read(resource("unknown-fields.json"), "future");

        assertThat(model.types()).anySatisfy(type -> assertThat(type.hasRole("SAGA")).isTrue());
        assertThat(model.application().revisionCommit()).isEqualTo("a1b2c3d");
        assertThat(model.application().revisionDirty()).isFalse();
    }

    @Test
    @DisplayName("rejects a newer format version and names both versions")
    void shouldRejectNewerFormatVersion() {
        assertThatThrownBy(() -> reader.read(resource("format-version-2.json"), "next"))
            .isInstanceOfSatisfying(DddlensException.class, e -> assertThat(e.code())
                .isEqualTo(DddlensException.INVALID_INPUT))
            .hasMessageContaining("next").hasMessageContaining("format version 2").hasMessageContaining("1");
    }

    @Test
    @DisplayName("rejects broken JSON, a JSON array and a missing format version with the label")
    void shouldRejectInvalidContent() {
        assertThatThrownBy(() -> reader.read(resource("broken.json"), "broken"))
            .isInstanceOf(DddlensException.class).hasMessageContaining("broken").hasMessageContaining("no valid JSON");
        assertThatThrownBy(() -> reader.read("[]", "array")).hasMessageContaining("array: no JSON object");
        assertThatThrownBy(() -> reader.read("{}", "empty")).hasMessageContaining("empty: no format version");
    }

    @Test
    @DisplayName("reads what the model export wrote without loss: the read exports of one file are equal")
    void shouldRoundTrip() {
        final String json = resource("current.json");

        final ExportedModel first = reader.read(json, "a");
        final ExportedModel second = reader.read(json, "a");

        assertThat(first).isEqualTo(second);
        assertThat(new ModelDiffService().compare(first, second).empty()).isTrue();
    }
}
