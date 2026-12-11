package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.RemoveClassEntry;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.UpsertClassEntry;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Changing a configuration file")
class YamlConfigurationEditAdapterTest {

    private static final String CONFIG = "version: 1\nbasePackage: com.example\nscope:\n  packages: [domain..]\n"
        + "classes:\n  - { class: domain.Order, role: AGGREGATE_ROOT }  # root\n";

    private final YamlConfigurationEditAdapter adapter = new YamlConfigurationEditAdapter();

    @TempDir
    private Path folder;

    @Test
    @DisplayName("writes a checked change while the file is unchanged and reports the new content")
    void shouldWriteAChange() throws Exception {
        final Path file = file(CONFIG);
        final EditableText read = adapter.read(file);
        final String changed = adapter.edit(read, new UpsertClassEntry(TypeRef.of("com.example.domain.OrderId"),
            List.of(Role.IDENTITY), false, null, null));

        final EditableText written = adapter.write(file, read.fingerprint(), changed);

        assertThat(Files.readString(file, StandardCharsets.UTF_8)).isEqualTo(CONFIG
            + "  - { class: domain.OrderId, role: IDENTITY }\n");
        assertThat(written.fingerprint()).isNotEqualTo(read.fingerprint()).isEqualTo(adapter.read(file).fingerprint());
        try (var files = Files.list(folder)) {
            assertThat(files).containsExactly(file);
        }
    }

    @Test
    @DisplayName("writes nothing if the file was changed outside since it was read")
    void shouldRejectAChangedFile() throws Exception {
        final Path file = file(CONFIG);
        final EditableText read = adapter.read(file);
        Files.writeString(file, CONFIG + "# edited\n", StandardCharsets.UTF_8);

        assertThatThrownBy(() -> adapter.write(file, read.fingerprint(), "version: 1\n"))
            .isInstanceOfSatisfying(DddlensException.class, e -> {
                assertThat(e.code()).isEqualTo(DddlensException.FILE_CHANGED);
                assertThat(e.getMessage()).contains("was changed outside");
            });
        assertThat(Files.readString(file, StandardCharsets.UTF_8)).endsWith("# edited\n");
    }

    @Test
    @DisplayName("rejects a change that does not fit and a file that is no valid YAML, naming line and column")
    void shouldRejectInvalidContent() throws Exception {
        final EditableText read = adapter.read(file(CONFIG));
        assertThatThrownBy(() -> adapter.edit(read, new RemoveClassEntry(TypeRef.of("com.example.Missing"))))
            .isInstanceOfSatisfying(DddlensException.class,
                e -> assertThat(e.code()).isEqualTo(DddlensException.INVALID_CONFIGURATION));

        final EditableText broken = adapter.read(file("version: 1\nclasses: [ {class: a\n"));
        assertThatThrownBy(() -> adapter.edit(broken, new RemoveClassEntry(TypeRef.of("a"))))
            .isInstanceOfSatisfying(DddlensException.class, e -> {
                assertThat(e.code()).isEqualTo(DddlensException.INVALID_CONFIGURATION);
                assertThat(e.getMessage()).contains("at line");
            });
    }

    @Test
    @DisplayName("rejects a result the reader of the configuration does not accept")
    void shouldCheckTheResult() throws Exception {
        final EditableText read = adapter.read(file("version: 1\nscope: wrong\n"));
        assertThatThrownBy(() -> adapter.edit(read, new UpsertClassEntry(TypeRef.of("a.B"), List.of(Role.ENTITY),
            false, null, null)))
            .isInstanceOfSatisfying(DddlensException.class, e -> {
                assertThat(e.code()).isEqualTo(DddlensException.INVALID_CONFIGURATION);
                assertThat(e.getMessage()).contains(folder.toString()).doesNotContain("dddlens-check-");
            });
    }

    @Test
    @DisplayName("reports a file that cannot be read")
    void shouldReportAMissingFile() {
        assertThatThrownBy(() -> adapter.read(folder.resolve("missing.yaml")))
            .isInstanceOfSatisfying(DddlensException.class,
                e -> assertThat(e.code()).isEqualTo(DddlensException.INVALID_CONFIGURATION));
    }

    private Path file(final String text) throws Exception {
        final Path file = folder.resolve("dddlens.yaml");
        Files.writeString(file, text, StandardCharsets.UTF_8);
        return file;
    }
}
