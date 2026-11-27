package de.kimmlingen.dddlens.application.service;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.model.AnalysisInput;
import de.kimmlingen.dddlens.application.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.model.PartitionsConfig;
import de.kimmlingen.dddlens.application.model.RoleSourceResult;
import de.kimmlingen.dddlens.application.model.SourceContext;
import de.kimmlingen.dddlens.application.model.TypeInventory;
import de.kimmlingen.dddlens.application.port.out.RoleSourcePort;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.AdapterType;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.Cardinality;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.Layer;
import de.kimmlingen.dddlens.domain.model.ModuleRef;
import de.kimmlingen.dddlens.domain.model.Relation;
import de.kimmlingen.dddlens.domain.model.RelationKind;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ModelAssemblyService: layer and module of every type")
class ModelAssemblyServiceTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.shop.domain.Order");

    private static final TypeRef SHARED = TypeRef.of("com.example.shop.shared.Money");

    private static final TypeRef CONTROLLER = TypeRef.of("com.example.shop.adapter.in.rest.OrdersController");

    private final ModelAssemblyService service = new ModelAssemblyService(List.of(), List.of());

    @Test
    @DisplayName("places the analysed types with their module and the adapter types in their layer")
    void shouldPlaceAnalysedAndAdapterTypes() {
        final ArchitectureModel placed = service.place(model(), configuration(List.of(
            new DddlensConfiguration.LayerConfig("shared..", "Shared kernel", "sk")), Map.of("shop-domain", "dom")));

        assertThat(placed.placements()).containsOnlyKeys(ORDER, SHARED, CONTROLLER);
        assertThat(placed.placements().get(ORDER))
            .isEqualTo(new TypePlacement(Layer.DOMAIN, new ModuleRef("shop-domain", "dom")));
        assertThat(placed.placements().get(SHARED).layer()).isEqualTo(new Layer("Shared kernel", "sk"));
        assertThat(placed.placements().get(CONTROLLER)).isEqualTo(new TypePlacement(Layer.INBOUND_ADAPTER, null));
        assertThat(placed.withFindings(List.of()).placements()).isEqualTo(placed.placements());
    }

    @Test
    @DisplayName("reports contradicting layers of the configuration as configuration error")
    void shouldRejectContradictingLayers() {
        final DddlensConfiguration configuration = configuration(List.of(
            new DddlensConfiguration.LayerConfig("domain..", "A", "a"),
            new DddlensConfiguration.LayerConfig("domain..", "B", "b")), Map.of());

        assertThatThrownBy(() -> service.place(model(), configuration))
            .isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-001")
            .hasMessageContaining("layers: com.example.shop.domain.Order");
    }

    @Test
    @DisplayName("resolves the classes of the parts like all class names: relative, qualified and nested")
    void shouldResolveClassesOfParts() {
        final TypeRef line = TypeRef.of("com.example.shop.domain.Order$Line");
        final TreeMap<TypeRef, TypeInfo> types = new TreeMap<>(model().types());
        types.put(line, TypeInfo.of(line, TypeKind.RECORD));
        final ArchitectureModel model = new ArchitectureModel(types, new TreeMap<>(), null, null, null);
        final DddlensConfiguration known = parts(List.of("domain.Order", "domain.Order.Line",
            "com.example.shop.shared.Money"));
        final DddlensConfiguration unknown = parts(List.of("domain.Order.Missing"));

        assertThat(service.partition(model, known, false).partitioning().declared()).isTrue();
        assertThatThrownBy(() -> service.partition(model, unknown, false))
            .isInstanceOf(DddlensException.class)
            .hasMessageContaining("unknown type com.example.shop.domain.Order.Missing");

        // a state of the code with the configuration of a later state: the entry is left out and reported, a part
        // left without content is no part
        final ArchitectureModel tolerant = service.partition(model, unknown, false, true);
        assertThat(tolerant.findings()).extracting(finding -> finding.category().code()).contains("DDDLENS-134");
        assertThat(tolerant.partitioning().declared()).isFalse();
        final ArchitectureModel mixed = service.partition(model, parts(List.of("domain.Order", "domain.Missing")),
            false, true);
        assertThat(mixed.partitioning().declared()).isTrue();
        assertThat(mixed.findings()).filteredOn(finding -> finding.category().code().equals("DDDLENS-134"))
            .hasSize(1);
    }

    @Test
    @DisplayName("derives the relations from the roles and adds those of the relation sources")
    void shouldDeriveRelationsAndAddThoseOfTheSources() {
        final TypeRef orderId = TypeRef.of("com.example.shop.domain.OrderId");
        final TypeRef summary = TypeRef.of("com.example.shop.domain.OrderSummary");
        final TypeInventory inventory = TypeInventory.of(List.of(
            TypeInfo.of(ORDER, TypeKind.CLASS).withFields(List.of(new FieldInfo("id", orderId, Cardinality.ONE),
                new FieldInfo("total", SHARED, Cardinality.ONE))),
            TypeInfo.of(orderId, TypeKind.RECORD), TypeInfo.of(SHARED, TypeKind.RECORD),
            TypeInfo.of(summary, TypeKind.RECORD)));
        final RoleSource yaml = RoleSource.of(RoleSourceKind.YAML_CLASS, "classes");
        final RoleSourcePort roles = new RoleSourcePort() {
            @Override
            public RoleSourceKind kind() {
                return RoleSourceKind.YAML_CLASS;
            }

            @Override
            public RoleSourceResult contribute(final SourceContext context) {
                return new RoleSourceResult(List.of(RoleAssignment.of(ORDER, Role.AGGREGATE_ROOT, yaml),
                    RoleAssignment.of(orderId, Role.IDENTITY, yaml), RoleAssignment.of(SHARED, Role.VALUE_OBJECT,
                        yaml), RoleAssignment.of(summary, Role.READ_MODEL, yaml)), null, null);
            }
        };
        final Relation mapped = Relation.of(summary, SHARED, RelationKind.MAPPED_BY);
        final DddlensConfiguration configuration = new DddlensConfiguration(1, "com.example.shop", null, null, null,
            null, List.of(new DddlensConfiguration.ClassConfig("domain.OrderSummary", List.of(), null, null, null,
                null, null, List.of("domain.Order"), null, null, false, false)), null, null, null);

        final ArchitectureModel model = new ModelAssemblyService(List.of(roles), List.of(context -> List.of(mapped)))
            .assemble(new SourceContext(configuration, inventory,
                new AnalysisInput(List.of(), List.of(), null)), false);

        assertThat(model.relations()).containsExactly(
            new Relation(ORDER, orderId, RelationKind.IDENTIFIED_BY, "id", Cardinality.ONE),
            new Relation(ORDER, SHARED, RelationKind.CONTAINS, "total", Cardinality.ONE),
            Relation.of(summary, ORDER, RelationKind.PROJECTED_FROM), mapped);
    }


    private static DddlensConfiguration parts(final List<String> classes) {
        return new DddlensConfiguration(1, "com.example.shop", null, null, null, null, null, null, null, null, null,
            null, null, new PartitionsConfig(null, List.of(new PartitionsConfig.PartitionConfig("Shop", null, false,
                null, null, null, null, classes, null)), null, null, true));
    }

    private static ArchitectureModel model() {
        final TreeMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(ORDER, new TypeInfo(ORDER, TypeKind.CLASS, null, null, null, null, null,
            "/repo/shop-domain-1.0.0.jar"));
        types.put(SHARED, new TypeInfo(SHARED, TypeKind.RECORD, null, null, null, null, null,
            "/repo/shop-domain-1.0.0.jar"));
        final AdapterModel adapters = new AdapterModel(null, List.of(new AdapterType(CONTROLLER,
            "OrdersController", false, false, false, false, null, null, null)), null, null, null, null, null);
        return new ArchitectureModel(types, new TreeMap<>(), null, null, null, adapters);
    }

    private static DddlensConfiguration configuration(final List<DddlensConfiguration.LayerConfig> layers,
            final Map<String, String> modules) {
        return new DddlensConfiguration(1, "com.example.shop", null, null, null, null, null, null, null, null, null,
            layers, modules);
    }
}
