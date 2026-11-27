package de.kimmlingen.dddlens.domain.export;

import de.kimmlingen.dddlens.domain.export.ExportedType.RolePair;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.domain.export.ExportFixtures.BASE;
import static de.kimmlingen.dddlens.domain.export.ExportFixtures.application;
import static de.kimmlingen.dddlens.domain.export.ExportFixtures.model;
import static de.kimmlingen.dddlens.domain.export.ExportFixtures.role;
import static de.kimmlingen.dddlens.domain.export.ExportFixtures.type;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

@DisplayName("Read model export")
class ExportedModelTest {

    @Nested
    @DisplayName("model")
    class Model {

        @Test
        @DisplayName("sorts types, relations and findings and finds a type by name")
        void shouldSortAndFindTypes() {
            final ExportedModel model = model("a", null, List.of(type("domain.Order"), type("domain.Customer")),
                List.of(ExportFixtures.relation("domain.Order", "domain.Line", "lines"),
                    ExportFixtures.relation("domain.Customer", "domain.Order", "orders")),
                List.of(ExportFixtures.finding("X", "DDDLENS-2", "WARNING", "domain.A", "b"),
                    ExportFixtures.finding("X", "DDDLENS-1", "WARNING", "domain.A", "a")), null);

            assertThat(model.types()).extracting(ExportedType::simpleName).containsExactly("Customer", "Order");
            assertThat(model.relations()).extracting(ExportedRelation::label).containsExactly("orders", "lines");
            assertThat(model.findings()).extracting(ExportedFinding::code).containsExactly("DDDLENS-1", "DDDLENS-2");
            assertThat(model.type(BASE + ".domain.Order")).isPresent();
            assertThat(model.type(BASE + ".domain.Missing")).isEmpty();
        }

        @Test
        @DisplayName("rejects a blank label, a format version below 1 and a type listed twice")
        void shouldRejectInvalidComponents() {
            assertThatIllegalArgumentException().isThrownBy(() -> model(" "));
            assertThatIllegalArgumentException().isThrownBy(() -> new ExportedModel("a", 0, null, null,
                application(), null, null, null, null));
            assertThatIllegalArgumentException().isThrownBy(() -> model("a", type("domain.A"), type("domain.A")))
                .withMessageContaining("domain.A");
        }

        @Test
        @DisplayName("normalises missing parts")
        void shouldNormaliseMissingParts() {
            final ExportedModel model = new ExportedModel("a", 1, " ", null, application(), null, null, null, null);

            assertThat(model.generatorVersion()).isNull();
            assertThat(model.language()).isEqualTo("en");
            assertThat(model.types()).isEmpty();
            assertThat(model.edgesOrEmpty()).isEqualTo(ExportedEdges.EMPTY);
        }

        @Test
        @DisplayName("knows edges and placement if the export records them or names its generator")
        void shouldTellWhetherEdgesAndPlacementAreKnown() {
            final ExportedType withoutPlacement = new ExportedType(BASE + ".A", "CLASS", List.of(), null, null, null);
            final ExportedModel old = model("old", null, List.of(withoutPlacement), List.of(), List.of(), null);
            final ExportedModel oldWithEdges = model("old", null, List.of(type("A")), List.of(), List.of(),
                ExportedEdges.EMPTY);
            final ExportedModel current = model("new", "0.1.0", List.of(withoutPlacement), List.of(), List.of(),
                null);

            assertThat(old.edgesKnown()).isFalse();
            assertThat(old.placementKnown()).isFalse();
            assertThat(oldWithEdges.edgesKnown()).isTrue();
            assertThat(oldWithEdges.placementKnown()).isTrue();
            assertThat(current.edgesKnown()).isTrue();
            assertThat(current.placementKnown()).isTrue();
        }
    }

    @Nested
    @DisplayName("type")
    class Type {

        @Test
        @DisplayName("derives role pair, simple name and placement")
        void shouldDeriveRolePairAndSimpleName() {
            final ExportedType type = type("domain.Order", "HEXAGONAL:PRIMARY_PORT", "DDD:AGGREGATE_ROOT");

            assertThat(type.rolePair()).isEqualTo(new RolePair("AGGREGATE_ROOT", "PRIMARY_PORT"));
            assertThat(type.rolePair().roles()).containsExactly("AGGREGATE_ROOT", "PRIMARY_PORT");
            assertThat(type.rolePair().isEmpty()).isFalse();
            assertThat(type.simpleName()).isEqualTo("Order");
            assertThat(type.hasPlacement()).isTrue();
            assertThat(type.hasRole("PRIMARY_PORT")).isTrue();
            assertThat(type.hasRole("SECONDARY_PORT")).isFalse();
            assertThat(new ExportedType("Plain", null, null, null, null, null).rolePair().isEmpty()).isTrue();
            assertThat(new ExportedType("Plain", null, null, null, null, "m").hasPlacement()).isTrue();
        }

        @Test
        @DisplayName("rejects a blank name and a role pair with null")
        void shouldRejectBlankName() {
            assertThatIllegalArgumentException().isThrownBy(() -> new ExportedType(" ", "CLASS", null, null, null,
                null));
            assertThatNullPointerException()
                .isThrownBy(() -> new RolePair(null, ""));
        }
    }

    @Nested
    @DisplayName("parts")
    class Parts {

        @Test
        @DisplayName("describe sources, operations and foreign keys")
        void shouldDescribeParts() {
            assertThat(role("DDD:ENTITY", "YAML_RULE", "entities", Map.of()).source())
                .isEqualTo("YAML_RULE entities");
            assertThat(role("DDD:ENTITY", "JMOLECULES", " ", Map.of()).source()).isEqualTo("JMOLECULES");
            assertThat(new ExportedOperation("place", "POST", "/orders").describe())
                .isEqualTo("place (POST /orders)");
            assertThat(new ExportedOperation("find", null, "/orders").describe()).isEqualTo("find (/orders)");
            assertThat(new ExportedOperation("find", "GET", " ").describe()).isEqualTo("find (GET)");
            assertThat(new ExportedOperation("plain", null, null).describe()).isEqualTo("plain");
            assertThat(new ExportedEdges.ForeignKey(null, "LINE", "ORDER_ID", "ORDERS", "ID").describe())
                .isEqualTo("LINE(ORDER_ID) -> ORDERS(ID)");
            assertThat(new ExportedEdges.ForeignKey("FK_1", "LINE", "ORDER_ID", "ORDERS", "ID").describe())
                .isEqualTo("FK_1: LINE(ORDER_ID) -> ORDERS(ID)");
        }

        @Test
        @DisplayName("shorten names below the base package")
        void shouldShortenNames() {
            assertThat(application().relative(BASE + ".domain.Order")).isEqualTo("domain.Order");
            assertThat(application().relative("org.other.Type")).isEqualTo("org.other.Type");
            assertThat(new ExportedApplication(null, " ", null, null, " ", false).relative("a.B")).isEqualTo("a.B");
            assertThat(application().relative(null)).isNull();
        }

        @Test
        @DisplayName("identify a finding by code, category and type, not by message")
        void shouldIdentifyFindingsWithoutMessage() {
            final ExportedFinding english = ExportFixtures.finding("C", "DDDLENS-103", "WARNING", "A", "no role");
            final ExportedFinding german = ExportFixtures.finding("C", "DDDLENS-103", "WARNING", "A", "keine Rolle");

            assertThat(english.key()).isEqualTo(german.key());
            assertThat(english.withType("x.B").type()).isEqualTo("x.B");
            assertThat(new ExportedFinding(null, null, null, " ", null).type()).isNull();
        }

        @Test
        @DisplayName("describe participants and relationships of a system")
        void shouldDescribeSystemParts() {
            final ExportedSystem system = new ExportedSystem("s", 1,
                List.of(new ExportedSystem.Participant("b", "external", null),
                    new ExportedSystem.Participant("a", "application", "analysed")), null,
                List.of(new ExportedSystem.ContextLink("b", "a", null, null),
                    new ExportedSystem.ContextLink("a", "b", "conformist", "declared")));

            assertThat(system.participants()).extracting(ExportedSystem.Participant::describe)
                .containsExactly("application, analysed", "external");
            assertThat(system.contextRelations()).extracting(ExportedSystem.ContextLink::describeKind)
                .containsExactly("conformist (declared)", "–");
            assertThat(system.contextRelations().get(1).kindOrigin()).isEqualTo("none");
            assertThat(system.interfaceRelations()).isEmpty();
            assertThatIllegalArgumentException().isThrownBy(() -> new ExportedSystem("", 1, null, null, null));
            assertThatIllegalArgumentException().isThrownBy(() -> new ExportedSystem("s", 0, null, null, null));
        }
    }
}
