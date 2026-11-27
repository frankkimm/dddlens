package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.AssignPartClass;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.RemoveClassEntry;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.UpsertClassEntry;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Editing a configuration as text")
class YamlTextEditorTest {

    private static final String CONFIG = """
        # Order example
        version: 1
        basePackage: com.example.orders

        rules:
          - { id: values, package: domain, kind: record, role: VALUE_OBJECT }

        classes:
          - { class: domain.Order, role: AGGREGATE_ROOT }   # the root
          # payments go out
          - { class: application.Payments, role: SECONDARY_PORT }

        adapters:
          apiModelPackage: api.model
        """;

    private static final TypeRef ORDER = TypeRef.of("com.example.orders.domain.Order");
    private static final TypeRef PAYMENTS = TypeRef.of("com.example.orders.application.Payments");
    private static final TypeRef EVENTS = TypeRef.of("com.example.orders.application.OrderEvents");

    @Nested
    @DisplayName("a single assignment")
    class SingleAssignment {

        @Test
        @DisplayName("is added after the last entry with its indent and marker")
        void shouldAddAnEntry() {
            assertThat(YamlTextEditor.apply(CONFIG, role(EVENTS, Role.SECONDARY_PORT))).isEqualTo(CONFIG.replace(
                "  - { class: application.Payments, role: SECONDARY_PORT }\n",
                "  - { class: application.Payments, role: SECONDARY_PORT }\n"
                    + "  - { class: application.OrderEvents, role: SECONDARY_PORT }\n"));
        }

        @Test
        @DisplayName("keeps CRLF line endings and the missing last line break")
        void shouldKeepLineEndings() {
            final String crlf = CONFIG.replace("\n", "\r\n");
            assertThat(YamlTextEditor.apply(crlf, role(EVENTS, Role.SECONDARY_PORT))).isEqualTo(crlf.replace(
                "SECONDARY_PORT }\r\n", "SECONDARY_PORT }\r\n  - { class: application.OrderEvents, role: SECONDARY_PORT"
                    + " }\r\n"));

            final String last = "version: 1\nclasses:\n  - { class: a.B, role: ENTITY }";
            assertThat(YamlTextEditor.apply(last, role(TypeRef.of("a.C"), Role.VALUE_OBJECT)))
                .isEqualTo(last + "\n  - { class: a.C, role: VALUE_OBJECT }");
        }

        @Test
        @DisplayName("replaces exactly the existing entry and keeps its comment")
        void shouldReplaceAnEntry() {
            final UpsertClassEntry change = new UpsertClassEntry(ORDER, List.of(Role.AGGREGATE_ROOT), false,
                new TreeMap<>(Map.of("identity", "id")), null);

            assertThat(YamlTextEditor.apply(CONFIG, change)).isEqualTo(CONFIG.replace(
                "{ class: domain.Order, role: AGGREGATE_ROOT }   # the root",
                "{ class: domain.Order, role: AGGREGATE_ROOT, identity: id }   # the root"));
        }

        @Test
        @DisplayName("replaces an entry in block style in block style")
        void shouldReplaceABlockEntry() {
            final String block = """
                version: 1
                classes:
                  - class: a.B
                    role: ENTITY # kept
                  - { class: a.C, role: VALUE_OBJECT }
                """;
            assertThat(YamlTextEditor.apply(block, new UpsertClassEntry(TypeRef.of("a.B"), List.of(Role.ENTITY,
                Role.SECONDARY_PORT), false, null, null))).isEqualTo(block.replace("    role: ENTITY # kept",
                    "    role: [ENTITY, SECONDARY_PORT] # kept"));
        }

        @Test
        @DisplayName("excludes a type with role IGNORE and writes a comment after a new entry")
        void shouldExcludeAndComment() {
            assertThat(YamlTextEditor.apply(CONFIG, new UpsertClassEntry(PAYMENTS, List.of(), true, null, null)))
                .isEqualTo(CONFIG.replace("application.Payments, role: SECONDARY_PORT",
                    "application.Payments, role: IGNORE"));
            assertThat(YamlTextEditor.apply(CONFIG, role(EVENTS, Role.SECONDARY_PORT)
                .withComment("adopted from analysis"))).contains(
                    "  - { class: application.OrderEvents, role: SECONDARY_PORT }  # adopted from analysis\n");
        }

        @Test
        @DisplayName("names a type outside the base package qualified and an aggregate relative")
        void shouldNameTypes() {
            final UpsertClassEntry change = new UpsertClassEntry(TypeRef.of("org.other.Store"),
                List.of(Role.REPOSITORY), false, new TreeMap<>(Map.of("aggregate", ORDER.qualifiedName())), null);
            assertThat(YamlTextEditor.apply(CONFIG, change))
                .contains("  - { class: org.other.Store, role: REPOSITORY, aggregate: domain.Order }\n");
        }

        @Test
        @DisplayName("starts the list after the rules, in an empty list or at the end")
        void shouldStartTheList() {
            final String withoutClasses = CONFIG.substring(0, CONFIG.indexOf("classes:"))
                + CONFIG.substring(CONFIG.indexOf("adapters:"));
            assertThat(YamlTextEditor.apply(withoutClasses, role(EVENTS, Role.SECONDARY_PORT)))
                .isEqualTo(withoutClasses.replace("role: VALUE_OBJECT }\n", "role: VALUE_OBJECT }\n\nclasses:\n"
                    + "  - { class: application.OrderEvents, role: SECONDARY_PORT }\n"));

            assertThat(YamlTextEditor.apply("version: 1\nclasses: []\nscope: {}\n", role(EVENTS, Role.ENTITY)))
                .isEqualTo("version: 1\nclasses:\n  - { class: com.example.orders.application.OrderEvents, role: "
                    + "ENTITY }\nscope: {}\n");
            assertThat(YamlTextEditor.apply("version: 1\n", role(TypeRef.of("a.B"), Role.ENTITY)))
                .isEqualTo("version: 1\n\nclasses:\n  - { class: a.B, role: ENTITY }\n");
        }

        @Test
        @DisplayName("appends to a list in flow style")
        void shouldAppendInFlowStyle() {
            assertThat(YamlTextEditor.apply("classes: [{ class: a.B, role: ENTITY }]\n",
                role(TypeRef.of("a.C"), Role.ENTITY)))
                .isEqualTo("classes: [{ class: a.B, role: ENTITY }, { class: a.C, role: ENTITY }]\n");
        }

        @Test
        @DisplayName("removes exactly the lines of an entry and keeps the comment before it")
        void shouldRemoveAnEntry() {
            assertThat(YamlTextEditor.apply(CONFIG, new RemoveClassEntry(ORDER)))
                .isEqualTo(CONFIG.replace("  - { class: domain.Order, role: AGGREGATE_ROOT }   # the root\n", ""));
            assertThat(YamlTextEditor.apply(CONFIG, new RemoveClassEntry(PAYMENTS)))
                .isEqualTo(CONFIG.replace("  - { class: application.Payments, role: SECONDARY_PORT }\n", ""));
        }

        @Test
        @DisplayName("leaves an empty list after removing the only entry")
        void shouldRemoveTheOnlyEntry() {
            assertThat(YamlTextEditor.apply("version: 1\nclasses:\n  - { class: a.B, role: ENTITY }\nscope: {}\n",
                new RemoveClassEntry(TypeRef.of("a.B")))).isEqualTo("version: 1\nclasses: []\nscope: {}\n");
        }

        @Test
        @DisplayName("refuses to remove an entry that does not exist")
        void shouldRejectAMissingEntry() {
            assertThatThrownBy(() -> YamlTextEditor.apply(CONFIG, new RemoveClassEntry(EVENTS)))
                .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("the classes of a part")
    class PartClasses {

        private static final String PARTS = """
            version: 1
            basePackage: com.example.shop
            partitions:
              - name: Ordering
                aggregates: [domain.Order]
              - name: Billing
                aggregates: [domain.Invoice]
                classes: [application.port.out.PaymentPort, application.Fees]
              - { name: Shared, packages: [domain.common..] }
            """;

        private static final TypeRef PAYMENT = TypeRef.of("com.example.shop.application.port.out.PaymentPort");

        @Test
        @DisplayName("names the type in its part and removes it from the other one")
        void shouldMoveAType() {
            assertThat(YamlTextEditor.apply(PARTS, new AssignPartClass("Ordering", PAYMENT))).isEqualTo(PARTS
                .replace("    aggregates: [domain.Order]\n", "    aggregates: [domain.Order]\n"
                    + "    classes: [application.port.out.PaymentPort]\n")
                .replace("classes: [application.port.out.PaymentPort, application.Fees]", "classes: [application.Fees]"));
        }

        @Test
        @DisplayName("adds to a list of classes and to a part in flow style")
        void shouldAddToAPart() {
            final TypeRef tax = TypeRef.of("com.example.shop.application.Tax");
            assertThat(YamlTextEditor.apply(PARTS, new AssignPartClass("Billing", tax)))
                .contains("classes: [application.port.out.PaymentPort, application.Fees, application.Tax]");
            assertThat(YamlTextEditor.apply(PARTS, new AssignPartClass("Shared", tax)))
                .contains("- { name: Shared, packages: [domain.common..], classes: [application.Tax] }");
        }

        @Test
        @DisplayName("leaves a part without its key when its only class moves away")
        void shouldRemoveTheOnlyClassInBlockStyle() {
            final String block = "partitions:\n  - name: A\n    classes:\n      - x.Y\n  - name: B\n";
            assertThat(YamlTextEditor.apply(block, new AssignPartClass("B", TypeRef.of("x.Y"))))
                .isEqualTo("partitions:\n  - name: A\n  - name: B\n    classes: [x.Y]\n");
        }

        @Test
        @DisplayName("changes nothing if the type is in its part already and rejects an unknown part")
        void shouldKeepAnExistingAssignment() {
            assertThat(YamlTextEditor.apply(PARTS, new AssignPartClass("Billing", PAYMENT))).isEqualTo(PARTS);
            assertThatThrownBy(() -> YamlTextEditor.apply(PARTS, new AssignPartClass("Stock", PAYMENT)))
                .isInstanceOf(IllegalArgumentException.class);
        }
    }

    private static UpsertClassEntry role(final TypeRef type, final Role role) {
        return new UpsertClassEntry(type, List.of(role), false, null, null);
    }
}
