package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.Provenance;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.Layer;
import de.kimmlingen.dddlens.domain.model.ModuleRef;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Model export: placement and versions")
class PlacementExportTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");

    private static final TypeRef LINE = TypeRef.of("com.example.domain.Line");

    private final ModelExportAdapter adapter = new ModelExportAdapter();

    @Test
    @DisplayName("writes generator, application version and placement in a stable order")
    void shouldWritePlacementAndVersions() throws Exception {
        final TreeMap<TypeRef, TypePlacement> placements = new TreeMap<>();
        placements.put(ORDER, new TypePlacement(Layer.DOMAIN, new ModuleRef("shop-domain", "dom")));
        placements.put(LINE, new TypePlacement(null, new ModuleRef("shop-domain", "dom")));

        final String json = adapter.export(model(placements), environment(new Provenance("shop", "1.2.0",
            "0.2.0"))).content();

        final JsonNode root = new ObjectMapper().readTree(json);
        assertThat(root.path("generator").path("dddlens").asText()).isEqualTo("0.2.0");
        assertThat(root.path("application").path("version").asText()).isEqualTo("1.2.0");
        final JsonNode order = root.path("types").get(1);
        assertThat(order.path("placement").path("layer").path("abbreviation").asText()).isEqualTo("d");
        assertThat(order.path("placement").path("module").asText()).isEqualTo("shop-domain");
        assertThat(root.path("types").get(0).path("placement").has("layer")).isFalse();
        assertThat(json.indexOf("\"formatVersion\"")).isLessThan(json.indexOf("\"generator\""));
        assertThat(json.indexOf("\"generator\"")).isLessThan(json.indexOf("\"language\""));
        assertThat(json.indexOf("\"basePackage\"")).isLessThan(json.indexOf("\"version\""));
    }

    @Test
    @DisplayName("leaves out unknown versions and placements")
    void shouldLeaveOutUnknownValues() throws Exception {
        final String json = adapter.export(model(new TreeMap<>()), environment(null)).content();

        final JsonNode root = new ObjectMapper().readTree(json);
        assertThat(root.has("generator")).isFalse();
        assertThat(root.path("application").has("version")).isFalse();
        assertThat(root.path("types").get(0).has("placement")).isFalse();
    }

    private static ArchitectureModel model(final TreeMap<TypeRef, TypePlacement> placements) {
        final TreeMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(ORDER, TypeInfo.of(ORDER, TypeKind.CLASS));
        types.put(LINE, TypeInfo.of(LINE, TypeKind.CLASS));
        final RoleSource source = new RoleSource(RoleSourceKind.YAML_CLASS, "classes[0]", 0);
        final TreeMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        roles.put(ORDER, new ResolvedRoles(new ResolvedRole(
            new RoleAssignment(ORDER, Role.AGGREGATE_ROOT, RoleDetails.none(), source), List.of()), null));
        roles.put(LINE, new ResolvedRoles(new ResolvedRole(
            new RoleAssignment(LINE, Role.ENTITY, RoleDetails.none(), source), List.of()), null));
        return new ArchitectureModel(types, roles, null, null, null, null, placements);
    }

    private static RenderingEnvironment environment(final Provenance provenance) {
        return new RenderingEnvironment(new DddlensConfiguration(1, "com.example", null, null, null, null, null,
            null, null, null), new AnalysisInput(null, null), Path.of("out"), null, provenance);
    }
}
