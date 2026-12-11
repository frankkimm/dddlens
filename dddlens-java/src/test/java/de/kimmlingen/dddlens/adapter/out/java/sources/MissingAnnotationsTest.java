package de.kimmlingen.dddlens.adapter.out.java.sources;

import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Annotations of missing types")
class MissingAnnotationsTest {

    private static final String SOURCE = """
        package demo;
        // @Publisher in a comment stays
        public class Sender {
            @Publisher(operation = @Operation(name = "a)b", values = {"x", "y"}),
                    note = '(')
            @Override
            public String toString() { return "@Publisher"; }
            @com.example.docs.Publisher void send() { }
            @Deprecated void old() { }
        }
        """;

    @Test
    @DisplayName("tells which missing types are used as annotation, not as value of another one")
    void shouldFindTheUsedAnnotations() {
        assertThat(MissingAnnotations.used(SOURCE, Set.of("com.example.docs.Publisher", "Generated", "Operation")))
            .containsExactly("Publisher");
    }

    @Test
    @DisplayName("blanks the annotations with their arguments and keeps lines, comments and strings")
    void shouldBlankTheAnnotations() {
        final String stripped = MissingAnnotations.strip(SOURCE, Set.of("Publisher"));

        assertThat(stripped).hasSameSizeAs(SOURCE);
        assertThat(stripped.lines().count()).isEqualTo(SOURCE.lines().count());
        assertThat(stripped).contains("// @Publisher in a comment stays", "return \"@Publisher\";", "@Override",
            "@Deprecated void old()").doesNotContain("@Publisher(", "operation =", "note =", "@com.example");
        assertThat(stripped).contains("void send() { }");
    }

    @Test
    @DisplayName("keeps annotations that are the value of another annotation")
    void shouldKeepAnnotationValues() {
        final String source = """
            @AllArgsConstructor(onConstructor = @__(@Autowired))
            @Wrapper({ @__, @Other })
            class Service { }
            """;

        assertThat(MissingAnnotations.used(source, Set.of("__"))).isEmpty();
        assertThat(MissingAnnotations.strip(source, Set.of("__"))).isEqualTo(source);
    }
}
