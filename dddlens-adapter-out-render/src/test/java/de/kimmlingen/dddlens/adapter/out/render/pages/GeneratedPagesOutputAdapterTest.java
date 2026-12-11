package de.kimmlingen.dddlens.adapter.out.render.pages;

import de.kimmlingen.dddlens.adapter.out.output.page.markdown.MarkdownPageAdapter;
import de.kimmlingen.dddlens.application.diagrams.port.out.PageWriteResult;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.output.Document;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("GeneratedPagesOutputAdapter")
class GeneratedPagesOutputAdapterTest {

    private final GeneratedPagesOutputAdapter adapter = new GeneratedPagesOutputAdapter();

    @TempDir
    private Path dir;

    @Test
    @DisplayName("keeps a handwritten file of another name and of the same name, and reports the latter")
    void shouldKeepForeignFiles() throws IOException {
        Files.writeString(dir.resolve("architecture.md"), "# Handwritten\n");
        Files.writeString(dir.resolve("billing.md"), "# Billing, written by hand\n");

        final PageWriteResult result = adapter.write(dir, List.of(page("order"), page("billing")), null);

        assertThat(result.written()).containsExactly("order.md");
        assertThat(result.foreign()).containsExactly("billing.md");
        assertThat(dir.resolve("architecture.md")).hasContent("# Handwritten");
        assertThat(dir.resolve("billing.md")).hasContent("# Billing, written by hand");
        assertThat(dir.resolve(GeneratedPagesOutputAdapter.LIST)).hasContent("order.md");
    }

    @Test
    @DisplayName("updates its own files, removes those no longer written and keeps one rewritten by hand")
    void shouldUpdateAndRemoveOwnFiles() throws IOException {
        adapter.write(dir, List.of(page("order"), page("billing"), page("audit")), null);
        Files.writeString(dir.resolve("audit.md"), "# Audit, now written by hand\n");

        final PageWriteResult result = adapter.write(dir, List.of(page("order")), null);

        assertThat(result.written()).containsExactly("order.md");
        assertThat(result.removed()).containsExactly("billing.md");
        assertThat(dir.resolve("billing.md")).doesNotExist();
        assertThat(dir.resolve("audit.md")).hasContent("# Audit, now written by hand");
        assertThat(dir.resolve(GeneratedPagesOutputAdapter.LIST)).hasContent("order.md");
    }

    @Test
    @DisplayName("writes and removes only within the scope of a run of selected applications")
    void shouldStayWithinTheScope() throws IOException {
        adapter.write(dir, List.of(page("order"), page("billing"), page("index")), null);

        final PageWriteResult result = adapter.write(dir, List.of(page("order")), Set.of("order.md"));

        assertThat(result.removed()).isEmpty();
        assertThat(dir.resolve("billing.md")).exists();
        assertThat(dir.resolve(GeneratedPagesOutputAdapter.LIST)).hasContent("billing.md\nindex.md\norder.md");
    }

    @Test
    @DisplayName("takes a file with the marking line as its own when the list is missing")
    void shouldRecogniseOwnFilesWithoutList() throws IOException {
        adapter.write(dir, List.of(page("order")), null);
        Files.delete(dir.resolve(GeneratedPagesOutputAdapter.LIST));

        final PageWriteResult result = adapter.write(dir, List.of(page("order")), null);

        assertThat(result.written()).containsExactly("order.md");
        assertThat(result.foreign()).isEmpty();
    }

    @Test
    @DisplayName("fails with the folder when it cannot be written")
    void shouldFailWithTheFolder() throws IOException {
        final Path file = Files.writeString(dir.resolve("not-a-folder"), "x");

        assertThatThrownBy(() -> adapter.write(file, List.of(page("order")), null))
            .isInstanceOf(DddlensException.class).hasMessageContaining("not-a-folder");
    }

    private static Document page(final String name) {
        return new Document(name + ".md", MarkdownPageAdapter.MARK + name + " -->\n# " + name + "\n");
    }

    @SuppressWarnings("unused")
    private static String read(final Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8);
    }
}
