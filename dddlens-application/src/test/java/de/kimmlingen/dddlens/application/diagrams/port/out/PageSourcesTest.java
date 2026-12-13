package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.domain.source.SourceCopies;
import de.kimmlingen.dddlens.domain.source.SourceRef;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Links of a page into the sources")
class PageSourcesTest {

    private static final Path PROJECT = Path.of("work", "shop").toAbsolutePath().normalize();

    @Test
    @DisplayName("resolves files and types with the repository of the project")
    void shouldResolveWithTheProject() {
        final PageSources sources = new PageSources("https://github.com/o/shop", "abc", PROJECT, Map.of(
            "com.example.Order", PROJECT.resolve("src/main/java/com/example/Order.java")));

        assertThat(sources.target(SourceRef.file("src/main/resources/order.bpmn", 3).link()))
            .isEqualTo("https://github.com/o/shop/blob/abc/src/main/resources/order.bpmn#L3");
        assertThat(sources.target(SourceRef.type("com.example.Order$Line", 8).link()))
            .isEqualTo("https://github.com/o/shop/blob/abc/src/main/java/com/example/Order.java#L8");
        assertThat(sources.target(SourceRef.type("com.example.Unknown", 8).link())).isNull();
        assertThat(sources.target("page:shop")).isNull();
    }

    @Test
    @DisplayName("leaves places of the project plain without anything known")
    void shouldLeavePlainWithoutProject() {
        assertThat(PageSources.NONE.target(SourceRef.file("src/order.bpmn", 3).link())).isNull();
        assertThat(PageSources.NONE.target(SourceRef.file("https://github.com/o/deploy", "def", "values.yaml", 2,
            null).link())).isEqualTo("https://github.com/o/deploy/blob/def/values.yaml#L2");
        assertThat(new PageContext("en", 1, null, null, null).sources()).isEqualTo(PageSources.NONE);
        assertThat(PageSources.outermost("a.B$C$D")).isEqualTo("a.B");
    }

    @Test
    @DisplayName("leaves a file of a fetched repository without web view as text instead of naming its copy")
    void shouldNotLeadToTheCopy() {
        final Path copy = Path.of("checkouts", "deploy").toAbsolutePath().normalize();
        final PageSources sources = new PageSources(null, null, null, null, new SourceCopies(Map.of(
            SourceCopies.key("https://git.internal.example/deploy.git", "def"), copy)));

        assertThat(sources.target(SourceRef.file("https://git.internal.example/deploy.git", "def", "values.yaml", 2,
            null).link())).isNull();
        assertThat(PageSources.NONE.target(SourceRef.file("https://git.internal.example/deploy.git", "def",
            "values.yaml", 2, null).link())).isNull();
    }
}
