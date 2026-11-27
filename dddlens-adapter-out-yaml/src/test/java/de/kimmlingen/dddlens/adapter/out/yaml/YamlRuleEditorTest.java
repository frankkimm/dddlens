package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.domain.correction.ConfigurationChange;
import de.kimmlingen.dddlens.domain.correction.PartSpec;
import de.kimmlingen.dddlens.domain.correction.RuleSpec;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Editing rules and parts as text")
class YamlRuleEditorTest {

    private static final String CONFIG = """
        version: 1
        basePackage: com.example.shop

        rules:
          - { id: identities, package: domain, kind: record, nameSuffix: Id, role: IDENTITY, priority: 10 }
          # values of the domain
          - { id: values, package: domain.., kind: record, role: VALUE_OBJECT }   # all records

        classes:
          - { class: domain.Order, role: AGGREGATE_ROOT }

        partitions:
          - name: Ordering
            description: Orders
            aggregates: [domain.Order]
          - name: Billing
            packages: [billing..]

        contextRelations:
          - { from: Billing, to: Ordering, kind: customer-supplier }
        """;

    private static final RuleSpec EVENTS = new RuleSpec("events", "domain.events", TypeKind.RECORD, "Event", null,
        List.of(Role.DOMAIN_EVENT), 5, false, false);

    @Nested
    @DisplayName("a rule")
    class Rules {

        @Test
        @DisplayName("is inserted before a rule with its comment block, with indent and marker of the list")
        void shouldInsertARule() {
            assertThat(YamlTextEditor.apply(CONFIG, new ConfigurationChange.InsertRule(1, EVENTS, null)))
                .isEqualTo(CONFIG.replace("  # values of the domain\n", "  - { id: events, package: domain.events, "
                    + "kind: record, nameSuffix: Event, role: DOMAIN_EVENT, priority: 5 }\n  # values of the domain\n"));
        }

        @Test
        @DisplayName("is appended at the end, with a comment, and starts the list before the classes")
        void shouldAppendARule() {
            assertThat(YamlTextEditor.apply(CONFIG, new ConfigurationChange.InsertRule(2, EVENTS,
                "adopted from analysis"))).contains("role: VALUE_OBJECT }   # all records\n  - { id: events, package: "
                    + "domain.events, kind: record, nameSuffix: Event, role: DOMAIN_EVENT, priority: 5 }  # adopted from "
                    + "analysis\n");
            final String without = "version: 1\nclasses:\n  - { class: a.B, role: ENTITY }\n";
            assertThat(YamlTextEditor.apply(without, new ConfigurationChange.InsertRule(0, new RuleSpec(null, "util",
                null, null, null, null, 0, false, true), null)))
                .isEqualTo("version: 1\nrules:\n  - { package: util, role: IGNORE }\n\nclasses:\n"
                    + "  - { class: a.B, role: ENTITY }\n");
        }

        @Test
        @DisplayName("is replaced keeping its comment and removed keeping the comment before it")
        void shouldReplaceAndRemove() {
            final RuleSpec values = new RuleSpec("values", "domain..", TypeKind.RECORD, null, null,
                List.of(Role.VALUE_OBJECT), 0, true, false);
            assertThat(YamlTextEditor.apply(CONFIG, new ConfigurationChange.ReplaceRule(1, values)))
                .isEqualTo(CONFIG.replace("role: VALUE_OBJECT }   # all records", "role: VALUE_OBJECT, query: true }"
                    + "   # all records"));
            assertThat(YamlTextEditor.apply(CONFIG, new ConfigurationChange.RemoveRule(0)))
                .isEqualTo(CONFIG.replace("  - { id: identities, package: domain, kind: record, nameSuffix: Id, role: "
                    + "IDENTITY, priority: 10 }\n", ""));
            assertThat(YamlTextEditor.apply("rules:\n  - { package: a, role: ENTITY }\n",
                new ConfigurationChange.RemoveRule(0))).isEqualTo("rules: []\n");
            assertThatThrownBy(() -> YamlTextEditor.apply(CONFIG, new ConfigurationChange.RemoveRule(2)))
                .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("a part")
    class Parts {

        @Test
        @DisplayName("is appended in the style of the last part")
        void shouldAddAPart() {
            assertThat(YamlTextEditor.apply(CONFIG, new ConfigurationChange.AddPart(new PartSpec("Stock",
                List.of("stock..", "storage"), "Goods in stock"))))
                .isEqualTo(CONFIG.replace("    packages: [billing..]\n", "    packages: [billing..]\n"
                    + "  - name: Stock\n    description: \"Goods in stock\"\n    packages: [stock.., storage]\n"));
            assertThat(YamlTextEditor.apply("version: 1\n", new ConfigurationChange.AddPart(new PartSpec("Stock",
                List.of("stock.."), null))))
                .isEqualTo("version: 1\n\npartitions:\n  - name: Stock\n    packages: [stock..]\n");
        }

        @Test
        @DisplayName("is renamed with its relations, gets packages and loses its description")
        void shouldChangeAPart() {
            assertThat(YamlTextEditor.apply(CONFIG, new ConfigurationChange.ChangePart("Ordering", new PartSpec("Sales",
                List.of("sales.."), null))))
                .isEqualTo(CONFIG.replace("  - name: Ordering\n    description: Orders\n    aggregates: [domain.Order]\n",
                    "  - name: Sales\n    aggregates: [domain.Order]\n    packages: [sales..]\n")
                    .replace("to: Ordering", "to: Sales"));
            assertThat(YamlTextEditor.apply(CONFIG, new ConfigurationChange.ChangePart("Billing", new PartSpec("Billing",
                List.of("billing..", "fees"), "Invoices"))))
                .contains("  - name: Billing\n    packages: [billing.., fees]\n    description: Invoices\n");
        }

        @Test
        @DisplayName("is removed with its lines")
        void shouldRemoveAPart() {
            assertThat(YamlTextEditor.apply(CONFIG, new ConfigurationChange.RemovePart("Billing")))
                .isEqualTo(CONFIG.replace("  - name: Billing\n    packages: [billing..]\n", ""));
        }
    }
}
