package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.SetProcessMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("YamlTextEditor – messages of processes")
class YamlProcessMessageEditorTest {

    @Test
    @DisplayName("adds the section, the list and an entry where they are missing")
    void shouldAddTheSections() {
        assertThat(YamlTextEditor.apply("version: 1\n", new SetProcessMessage("DocumentReceived", "documents",
            null))).isEqualTo("version: 1\n\nprocesses:\n  messages:\n    - { message: DocumentReceived, "
                + "channel: documents }\n");
        assertThat(YamlTextEditor.apply("processes:\n  enabled: true\n", new SetProcessMessage("Paid", null,
            "payments.yaml#paid"))).isEqualTo("processes:\n  enabled: true\n  messages:\n    - { message: Paid, "
                + "contract: \"payments.yaml#paid\" }\n");
        assertThat(YamlTextEditor.apply("processes:\n  messages: []\n", new SetProcessMessage("Paid", "paid", null)))
            .isEqualTo("processes:\n  messages:\n    - { message: Paid, channel: paid }\n");
    }

    @Test
    @DisplayName("replaces the entry of the same message and appends a new one")
    void shouldReplaceAndAppend() {
        final String config = "processes:\n  messages:\n    - { message: Paid, channel: paid }  # by hand\n";

        assertThat(YamlTextEditor.apply(config, new SetProcessMessage("Paid", "payments", null)))
            .isEqualTo(config.replace("channel: paid", "channel: payments"));
        assertThat(YamlTextEditor.apply(config, new SetProcessMessage("Sent", "sent", null)))
            .isEqualTo(config + "    - { message: Sent, channel: sent }\n");
        final String two = config + "    - { message: Closed, contract: \"c.yaml#closed\" }\n";
        assertThat(YamlTextEditor.apply(two, new SetProcessMessage("Paid", "payments", null)))
            .isEqualTo(two.replace("channel: paid", "channel: payments"));
    }

    @Test
    @DisplayName("rejects a section that is no block mapping and an assignment without a single target")
    void shouldRejectWhatItCannotChange() {
        assertThatThrownBy(() -> YamlTextEditor.apply("processes: { enabled: true }\n", new SetProcessMessage("Paid",
            "paid", null))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SetProcessMessage("Paid", "paid", "a.yaml#b"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SetProcessMessage(" ", "paid", null)).isInstanceOf(IllegalArgumentException.class);
    }
}
