package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.SetAccess;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("YamlTextEditor – access of port methods")
class YamlAccessEditorTest {

    private static final String METHOD = "application.port.out.OrderPort.process";

    @Test
    @DisplayName("adds the sections up to the access list where they are missing")
    void shouldAddTheSections() {
        assertThat(YamlTextEditor.apply("version: 1\n", new SetAccess(METHOD, null, "write"))).isEqualTo(
            "version: 1\n\ndiagrams:\n  useCases:\n    access:\n      - { method: " + METHOD + ", access: write }\n");
        assertThat(YamlTextEditor.apply("version: 1\ndiagrams:\n  adapters: true\n", new SetAccess(METHOD, null,
            "read"))).isEqualTo("version: 1\ndiagrams:\n  adapters: true\n  useCases:\n    access:\n"
                + "      - { method: " + METHOD + ", access: read }\n");
        assertThat(YamlTextEditor.apply("diagrams:\n  useCases: false\n", new SetAccess(METHOD, null, "none")))
            .isEqualTo("diagrams:\n  useCases:\n    enabled: false\n    access:\n      - { method: " + METHOD
                + ", access: none }\n");
        assertThat(YamlTextEditor.apply("diagrams:\n  useCases:\n    select: writing\n", new SetAccess(METHOD,
            "orders", "write"))).isEqualTo("diagrams:\n  useCases:\n    select: writing\n    access:\n"
                + "      - { method: " + METHOD + ", tables: { orders: write } }\n");
    }

    @Test
    @DisplayName("changes an entry, adds an exception for a table and appends a new entry")
    void shouldChangeAnEntry() {
        final String config = "diagrams:\n  useCases:\n    access:\n      - { method: " + METHOD
            + ", access: read }  # set by hand\n";

        assertThat(YamlTextEditor.apply(config, new SetAccess(METHOD, null, "write")))
            .isEqualTo(config.replace("access: read", "access: write"));
        assertThat(YamlTextEditor.apply(config, new SetAccess(METHOD, "audit", "none")))
            .isEqualTo(config.replace("access: read }", "access: read, tables: { audit: none } }"));
        assertThat(YamlTextEditor.apply(config, new SetAccess("OrderPort.sync", null, "write"))).isEqualTo(config
            + "      - { method: OrderPort.sync, access: write }\n");
    }

    @Test
    @DisplayName("removes a setting, the entry once it is empty and changes nothing for a missing setting")
    void shouldRemoveASetting() {
        final String config = "diagrams:\n  useCases:\n    access:\n      - { method: " + METHOD
            + ", access: read, tables: { audit: none } }\n      - { method: OrderPort.sync, access: write }\n";

        assertThat(YamlTextEditor.apply(config, new SetAccess(METHOD, "audit", null)))
            .isEqualTo(config.replace(", tables: { audit: none }", ""));
        assertThat(YamlTextEditor.apply(config, new SetAccess("OrderPort.sync", null, null)))
            .isEqualTo(config.replace("      - { method: OrderPort.sync, access: write }\n", ""));
        final String single = "diagrams:\n  useCases:\n    access:\n      - { method: OrderPort.sync, access: write }\n";
        assertThat(YamlTextEditor.apply(single, new SetAccess("OrderPort.sync", null, null)))
            .isEqualTo("diagrams:\n  useCases:\n    access: []\n");
        assertThat(YamlTextEditor.apply("version: 1\n", new SetAccess(METHOD, null, null))).isEqualTo("version: 1\n");
    }

    @Test
    @DisplayName("rejects use cases in flow style and an invalid value")
    void shouldRejectWhatItCannotChange() {
        assertThatThrownBy(() -> YamlTextEditor.apply("diagrams:\n  useCases: { select: writing }\n",
            new SetAccess(METHOD, null, "write"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SetAccess(METHOD, null, "sometimes")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SetAccess(" ", null, "read")).isInstanceOf(IllegalArgumentException.class);
    }
}
