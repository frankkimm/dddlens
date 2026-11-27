package de.kimmlingen.dddlens.domain.output;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Document")
class DocumentTest {

    @Test
    @DisplayName("keeps a relative file name and its content, also in a subdirectory and with empty content")
    void shouldAcceptRelativeFileNames() {
        assertThat(new Document("report.md", "text").fileName()).isEqualTo("report.md");
        assertThat(new Document("docs/model.json", "").content()).isEmpty();
    }

    @Test
    @DisplayName("rejects blank and absolute names and names leaving the output directory")
    void shouldRejectInvalidFileNames() {
        for (final String fileName : List.of("", "  ", "/report.md", "C:/report.md", "a\\report.md", "../report.md",
            "a/../b.md", "a//b.md", "./b.md", "a/")) {
            assertThatThrownBy(() -> new Document(fileName, "text")).as(fileName)
                .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("rejects missing name or content")
    void shouldRejectNull() {
        assertThatThrownBy(() -> new Document(null, "text")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Document("report.md", null)).isInstanceOf(NullPointerException.class);
    }
}
