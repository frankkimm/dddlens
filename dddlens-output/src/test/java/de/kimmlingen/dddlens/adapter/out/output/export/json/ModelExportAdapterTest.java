package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.diagrams.model.DiagramImages;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramNaming;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.export.ExportedViews;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.Cardinality;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.Relation;
import de.kimmlingen.dddlens.domain.model.RelationKind;
import de.kimmlingen.dddlens.domain.model.Scope;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ModelExportAdapter")
class ModelExportAdapterTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");
    private static final TypeRef ORDER_ID = TypeRef.of("com.example.domain.OrderId");
    private static final TypeRef DRAFT = TypeRef.of("com.example.domain.Draft");
    private static final TypeRef HELPER = TypeRef.of("com.example.util.Helper");
    private static final TypeRef ORDERS = TypeRef.of("com.example.application.Orders");

    private final ModelExportAdapter adapter = new ModelExportAdapter();

    @Test
    @DisplayName("writes format version, application, types, relations and findings in a fixed layout")
    void shouldWriteCompleteDocument() {
        final Document document = adapter.export(model(), environment("en", null));

        assertThat(document.fileName()).isEqualTo("model.json");
        assertThat(document.content()).isEqualTo("""
            {
              "formatVersion": 1,
              "language": "en",
              "application": {
                "basePackage": "com.example",
                "scope": [
                  "domain..",
                  "application.."
                ],
                "ignoredPackages": []
              },
              "types": [
                {
                  "name": "com.example.application.Orders",
                  "kind": "INTERFACE",
                  "roles": [
                    {
                      "family": "DDD",
                      "role": "REPOSITORY",
                      "source": {
                        "kind": "YAML_CLASS",
                        "ref": "classes[1]",
                        "priority": 0
                      },
                      "details": {
                        "aggregate": "com.example.domain.Order"
                      },
                      "overruled": []
                    },
                    {
                      "family": "HEXAGONAL",
                      "role": "SECONDARY_PORT",
                      "source": {
                        "kind": "YAML_RULE",
                        "ref": "ports",
                        "priority": 5
                      },
                      "details": {},
                      "overruled": []
                    }
                  ]
                },
                {
                  "name": "com.example.domain.Draft",
                  "kind": "CLASS",
                  "roles": []
                },
                {
                  "name": "com.example.domain.Order",
                  "kind": "CLASS",
                  "roles": [
                    {
                      "family": "DDD",
                      "role": "AGGREGATE_ROOT",
                      "source": {
                        "kind": "YAML_CLASS",
                        "ref": "classes[0]",
                        "priority": 0
                      },
                      "details": {
                        "identityField": "id"
                      },
                      "overruled": [
                        {
                          "role": "ENTITY",
                          "source": {
                            "kind": "YAML_RULE",
                            "ref": "entities",
                            "priority": 0
                          }
                        }
                      ]
                    }
                  ]
                },
                {
                  "name": "com.example.domain.OrderId",
                  "kind": "RECORD",
                  "roles": [
                    {
                      "family": "DDD",
                      "role": "IDENTITY",
                      "source": {
                        "kind": "YAML_RULE",
                        "ref": "ids",
                        "priority": 10
                      },
                      "details": {
                        "identityOf": "com.example.domain.Order"
                      },
                      "overruled": []
                    }
                  ]
                }
              ],
              "relations": [
                {
                  "from": "com.example.application.Orders",
                  "to": "com.example.domain.Order",
                  "kind": "MANAGES",
                  "label": null,
                  "cardinality": "ONE"
                },
                {
                  "from": "com.example.domain.Order",
                  "to": "com.example.domain.OrderId",
                  "kind": "IDENTIFIED_BY",
                  "label": "id",
                  "cardinality": "ONE"
                }
              ],
              "findings": [
                {
                  "category": "UNASSIGNED_IN_SCOPE",
                  "code": "DDDLENS-103",
                  "severity": "WARNING",
                  "type": "com.example.domain.Draft",
                  "message": "com.example.domain.Draft has no role."
                },
                {
                  "category": "NO_ROLES_AT_ALL",
                  "code": "DDDLENS-110",
                  "severity": "INFO",
                  "type": null,
                  "message": "No type has a role; no diagram is rendered."
                }
              ]
            }
            """);
    }

    @Test
    @DisplayName("lists types in scope without a role and leaves out types outside the scope")
    void shouldCoverTheScope() throws Exception {
        final JsonNode types = new ObjectMapper().readTree(adapter.export(model(), environment("en", null))
            .content()).get("types");

        assertThat(types.findValuesAsText("name")).contains(DRAFT.qualifiedName())
            .doesNotContain(HELPER.qualifiedName());
    }

    @Test
    @DisplayName("writes the finding messages in the language of the output and names the language")
    void shouldTranslateFindings() throws Exception {
        final JsonNode german = new ObjectMapper().readTree(adapter.export(model(), environment("de", null))
            .content());

        assertThat(german.get("language").asText()).isEqualTo("de");
        assertThat(german.get("findings").get(0).get("message").asText())
            .isEqualTo("com.example.domain.Draft hat keine Rolle.");
        assertThat(german.get("findings").get(0).get("code").asText()).isEqualTo("DDDLENS-103");
    }

    @Test
    @DisplayName("names the file after the naming scheme")
    void shouldNameFileAfterScheme() {
        assertThat(adapter.export(model(), environment("de", DiagramNaming.LEGACY_DE)).fileName())
            .isEqualTo("modell.json");
    }

    @Test
    @DisplayName("is deterministic and valid JSON with special characters")
    void shouldBeDeterministicAndEscape() throws Exception {
        final ArchitectureModel model = model().withFindings(List.of(
            Finding.of(FindingCategory.DLC_REJECTED, null, "Größe \"quoted\" \\ back\tslash")));

        final String first = adapter.export(model, environment("en", null)).content();
        final String second = new ModelExportAdapter().export(model, environment("en", null)).content();

        assertThat(second).isEqualTo(first).endsWith("}\n").doesNotContain("\r");
        assertThat(new ObjectMapper().readTree(first).get("findings").findValuesAsText("message"))
            .contains("DomainLifeCycles rejected the model for the sequence diagrams: Größe \"quoted\" \\ back\tslash");
    }

    @Test
    @DisplayName("exports an empty model")
    void shouldExportEmptyModel() throws Exception {
        final ArchitectureModel empty = new ArchitectureModel(new TreeMap<>(), new TreeMap<>(), null, null, null);

        final JsonNode document = new ObjectMapper().readTree(adapter.export(empty, environment("en", null))
            .content());

        assertThat(document.get("types")).isEmpty();
        assertThat(document.get("relations")).isEmpty();
        assertThat(document.get("findings")).isEmpty();
    }

    @Test
    @DisplayName("names the diagrams with their images, which a reader takes back, and leaves them out without")
    void shouldExportTheDiagramsWithTheirImages() throws Exception {
        final List<DiagramImages> diagrams = List.of(
            new DiagramImages("DOMAIN_AGGREGATE", "aggregate-Order", "Aggregate Order", ORDER.qualifiedName(),
                "domain/aggregate-Order.svg", "domain/aggregate-Order.plantuml.svg"),
            new DiagramImages("SEQUENCE", "sequence-PlaceOrder", "PlaceOrder", ORDERS.qualifiedName(), null,
                "sequences/sequence-PlaceOrder.plantuml.svg"),
            new DiagramImages("MODULES", "modules", "Modules", null, "modules/modules.svg", null));

        final String json = adapter.export(model(), environment("en", null), diagrams).content();

        final JsonNode exported = new ObjectMapper().readTree(json).get("diagrams");
        assertThat(exported).hasSize(3);
        assertThat(exported.get(1).has("nomnoml")).isFalse();
        assertThat(exported.get(2).has("subject")).isFalse();
        assertThat(new ModelExportReaderAdapter().read(json, "with diagrams").views().diagrams())
            .containsExactlyElementsOf(diagrams.stream().map(each -> new ExportedViews.Diagram(each.kind(), each.id(),
                each.title(), each.subject(), each.nomnoml(), each.plantUml())).toList());
        assertThat(new ObjectMapper().readTree(adapter.export(model(), environment("en", null), List.of())
            .content()).has("diagrams")).isFalse();
    }

    private static ArchitectureModel model() {
        final var types = new TreeMap<TypeRef, TypeInfo>();
        types.put(ORDER, TypeInfo.of(ORDER, TypeKind.CLASS));
        types.put(ORDER_ID, TypeInfo.of(ORDER_ID, TypeKind.RECORD));
        types.put(DRAFT, TypeInfo.of(DRAFT, TypeKind.CLASS));
        types.put(HELPER, TypeInfo.of(HELPER, TypeKind.CLASS));
        types.put(ORDERS, TypeInfo.of(ORDERS, TypeKind.INTERFACE));
        final var roles = new TreeMap<TypeRef, ResolvedRoles>();
        roles.put(ORDER, new ResolvedRoles(new ResolvedRole(
            new RoleAssignment(ORDER, Role.AGGREGATE_ROOT,
                new RoleDetails("id", null, null, null, null, false, null, null, null, null),
                new RoleSource(RoleSourceKind.YAML_CLASS, "classes[0]", 0)),
            List.of(new RoleAssignment(ORDER, Role.ENTITY, RoleDetails.none(),
                new RoleSource(RoleSourceKind.YAML_RULE, "entities", 0)))), null));
        roles.put(ORDER_ID, new ResolvedRoles(new ResolvedRole(
            new RoleAssignment(ORDER_ID, Role.IDENTITY,
                new RoleDetails(null, ORDER, null, null, null, false, null, null, null, null),
                new RoleSource(RoleSourceKind.YAML_RULE, "ids", 10)), List.of()), null));
        roles.put(ORDERS, new ResolvedRoles(
            new ResolvedRole(new RoleAssignment(ORDERS, Role.REPOSITORY,
                new RoleDetails(null, null, null, ORDER, null, false, null, null, null, null),
                new RoleSource(RoleSourceKind.YAML_CLASS, "classes[1]", 0)), List.of()),
            new ResolvedRole(new RoleAssignment(ORDERS, Role.SECONDARY_PORT, RoleDetails.none(),
                new RoleSource(RoleSourceKind.YAML_RULE, "ports", 5)), List.of())));
        final var relations = new TreeSet<>(List.of(
            new Relation(ORDER, ORDER_ID, RelationKind.IDENTIFIED_BY, "id", Cardinality.ONE),
            new Relation(ORDERS, ORDER, RelationKind.MANAGES, null, null)));
        final var findings = new TreeSet<>(List.of(
            Finding.of(FindingCategory.UNASSIGNED_IN_SCOPE, DRAFT, DRAFT.qualifiedName()),
            Finding.of(FindingCategory.NO_ROLES_AT_ALL, null)));
        final Scope scope = new Scope(List.of(new PackagePattern("com.example.domain.."),
            new PackagePattern("com.example.application..")), List.of(), Set.of());
        return new ArchitectureModel(types, roles, relations, findings, scope);
    }

    private static RenderingEnvironment environment(final String language, final String fileNames) {
        final var output = new DddlensConfiguration.OutputConfig(null, null, language, null, fileNames, null, null,
            null);
        final var scope = new DddlensConfiguration.ScopeConfig(List.of("domain..", "application.."), null, null);
        return new RenderingEnvironment(new DddlensConfiguration(1, "com.example", scope, null, null, null, null,
            null, null, output), new AnalysisInput(null, null), Path.of("enhanced"));
    }
}
