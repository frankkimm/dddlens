package de.kimmlingen.dddlens.domain.source;

import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class SourceCopiesTest {

    @TempDir
    private Path copy;

    @Test
    @DisplayName("leads to the web view of a known host and else nowhere, not to the file of the copy")
    void shouldPreferTheWebViewAndElseTheCopy() {
        final SourceCopies copies = new SourceCopies(Map.of(SourceCopies.key("https://git.internal.example/c.git",
            "abc"), copy, SourceCopies.key("https://github.com/example/c.git", "abc"), copy));

        assertThat(copies.target(SourceRef.file("https://github.com/example/c.git", "abc", "values.yaml", 3, null)
            .link())).isEqualTo("https://github.com/example/c/blob/abc/values.yaml#L3");
        assertThat(copies.target(SourceRef.file("https://git.internal.example/c.git", "abc", "values.yaml", 3, null)
            .link())).isNull();
        assertThat(copies.target(SourceRef.file("https://git.internal.example/c.git", "other", "values.yaml", 3,
            null).link())).isNull();
        assertThat(copies.target("diagram:x")).isNull();
    }

    @Test
    @DisplayName("keeps places with a copy of their own, of the project or of a type")
    void shouldKeepOtherPlaces() {
        final SourceCopies copies = new SourceCopies(Map.of(SourceCopies.key("r", "abc"), copy));
        final SourceRef own = SourceRef.file("r", "abc", "a.yaml", 1, Path.of("elsewhere"));
        final SourceRef project = SourceRef.file("a.yaml", 1);
        final SourceRef type = SourceRef.type("com.example.Order", 4);

        assertThat(copies.located(own)).isSameAs(own);
        assertThat(copies.located(project)).isSameAs(project);
        assertThat(copies.located(type)).isSameAs(type);
        assertThat(copies.located(SourceRef.file("r", "abc", "a.yaml", 1, null)).copy()).isEqualTo(copy);
        assertThat(SourceCopies.NONE.copies()).isEmpty();
        assertThat(SourceCopies.key("r", null)).isEqualTo("r|");
    }
}
