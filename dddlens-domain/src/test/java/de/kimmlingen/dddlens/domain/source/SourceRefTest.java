package de.kimmlingen.dddlens.domain.source;

import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Places in the sources")
class SourceRefTest {

    private static final Path PROJECT = Path.of("work", "shop").toAbsolutePath().normalize();

    @Test
    @DisplayName("carries the place through the link of a cell")
    void shouldRoundTripTheLink() {
        final SourceRef place = SourceRef.file("https://github.com/o/r.git", "abc", "charts/a b|c.yaml", 7,
            PROJECT);

        assertThat(place.link()).startsWith(SourceRef.PREFIX);
        assertThat(SourceRef.parse(place.link())).contains(place);
        assertThat(SourceRef.parse(SourceRef.type("com.example.Order$Line", 3).link()))
            .contains(SourceRef.type("com.example.Order$Line", 3));
        assertThat(SourceRef.parse("page:shop")).isEmpty();
        assertThat(SourceRef.parse("source:FILE|x")).isEmpty();
        assertThat(SourceRef.parse("source:NONE|1||||a")).isEmpty();
        assertThat(SourceRef.parse(null)).isEmpty();
    }

    @Test
    @DisplayName("links into the web view of the host at the commit and never to a local file")
    void shouldBuildTheTarget() {
        assertThat(SourceRef.file("src/main/resources/order.bpmn", 12).within("git@github.com:o/r.git", "abc",
            PROJECT).target()).contains("https://github.com/o/r/blob/abc/src/main/resources/order.bpmn#L12");
        assertThat(SourceRef.file("src/order.bpmn", 12).within(null, null, PROJECT).target()).isEmpty();
        assertThat(SourceRef.file("src/order.bpmn", 12).within("https://git.internal.example/o/r", "abc", PROJECT)
            .target()).isEmpty();
        assertThat(SourceRef.file(PROJECT.resolve("src/order.bpmn").toString(), 4).within(
            "https://gitlab.example.com/o/r", "abc", PROJECT).target())
                .contains("https://gitlab.example.com/o/r/-/blob/abc/src/order.bpmn#L4");
        final Path elsewhere = Path.of("other", "x.bpmn").toAbsolutePath().normalize();
        assertThat(SourceRef.file(elsewhere.toString(), 4).within("https://github.com/o/r", "abc", PROJECT)
            .target()).isEmpty();
        assertThat(SourceRef.file("src/order.bpmn", 1).target()).isEmpty();
        assertThat(SourceRef.type("com.example.Order", 1).within(null, null, PROJECT).target()).isEmpty();
    }

    @Test
    @DisplayName("keeps the repository a place brings along and turns a type into its file")
    void shouldKeepOwnRepository() {
        final SourceRef own = SourceRef.file("https://github.com/o/deploy", "def", "values.yaml", 2, null);

        assertThat(own.within("https://github.com/o/shop", "abc", PROJECT)).isEqualTo(own);
        assertThat(own.target()).contains("https://github.com/o/deploy/blob/def/values.yaml#L2");
        assertThat(SourceRef.type("com.example.Order", 9).within(null, null, PROJECT).inFile(PROJECT.resolve(
            "src/main/java/com/example/Order.java")).target()).isEmpty();
        assertThat(SourceRef.type("com.example.Order", 9).within("https://github.com/o/r", "abc", PROJECT).inFile(
            PROJECT.resolve("src/main/java/com/example/Order.java")).target())
                .contains("https://github.com/o/r/blob/abc/src/main/java/com/example/Order.java#L9");
        assertThat(new SourceRef(SourceRef.Kind.FILE, " ", " ", "a\\b.txt", -3, null)).satisfies(place -> {
            assertThat(place.repository()).isNull();
            assertThat(place.commit()).isNull();
            assertThat(place.path()).isEqualTo("a/b.txt");
            assertThat(place.line()).isZero();
        });
        assertThatThrownBy(() -> SourceRef.file(" ", 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SourceRef(null, null, null, "a", 1, null))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
