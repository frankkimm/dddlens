package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.output.Document;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("TextFileAdapter")
class TextFileAdapterTest {

    private final TextFileAdapter adapter = new TextFileAdapter();

    @TempDir
    private Path temp;

    @Test
    @DisplayName("writes documents into a new directory and reads them back in UTF-8")
    void shouldWriteAndRead() {
        final Path directory = temp.resolve("out/diff");

        final List<Path> written = adapter.write(directory, List.of(new Document("a.md", "Änderung\n"),
            new Document("sub/b.json", "{}\n")));

        assertThat(written).containsExactly(directory.resolve("a.md"), directory.resolve("sub/b.json"));
        assertThat(adapter.read(directory.resolve("a.md"))).contains("Änderung\n");
    }

    @Test
    @DisplayName("reads nothing for a missing file or a directory")
    void shouldReadNothingForMissingFile() {
        assertThat(adapter.read(temp.resolve("missing.json"))).isEmpty();
        assertThat(adapter.read(temp)).isEmpty();
    }

    @Test
    @DisplayName("fails with the output error if a file cannot be written")
    void shouldFailIfFileCannotBeWritten() throws IOException {
        final Path blocked = temp.resolve("blocked");
        Files.writeString(blocked, "a file, not a directory", StandardCharsets.UTF_8);

        assertThatThrownBy(() -> adapter.write(blocked, List.of(new Document("a.md", "x"))))
            .isInstanceOfSatisfying(DddlensException.class, e -> assertThat(e.code())
                .isEqualTo(DddlensException.OUTPUT_FAILED));
    }
}
