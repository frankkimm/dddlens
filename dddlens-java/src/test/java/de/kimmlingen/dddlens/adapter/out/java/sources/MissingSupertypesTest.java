package de.kimmlingen.dddlens.adapter.out.java.sources;

import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Missing direct supertypes in the sources")
class MissingSupertypesTest {

    private static SortedSet<String> set(final String... names) {
        return new TreeSet<>(Set.of(names));
    }

    @Test
    @DisplayName("finds a missing interface after implements, past annotations, type arguments and comments")
    void shouldFindMissingInterface() {
        final String text = """
            package com.example.web;

            import com.example.generated.OrdersApi;

            /** implements OtherApi, only in a comment. */
            @Path("/orders") // class Fake implements OtherApi
            public class OrdersResource<T extends Comparable<T>>
                    extends Base<Map<String, T>> implements @Marked("x, y") OrdersApi, Runnable {
                private final String text = "class Fake implements OtherApi {";
                public Class<?> type() { return OrdersResource.class; }
            }
            """;

        assertThat(MissingSupertypes.in(text, "com.example.web", Set.of("OrdersApi", "OtherApi")))
            .containsExactlyEntriesOf(Map.of("com.example.web.OrdersResource", set("OrdersApi")));
    }

    @Test
    @DisplayName("finds missing supertypes of nested types and records, qualified names and leaves local types out")
    void shouldFindMissingSupertypesOfNestedTypes() {
        final String text = """
            package com.example.web;

            class Outer extends com.example.generated.BaseMapper {
                interface Inner extends ItemsApi { }
                record Item(String name) implements Named, ItemsApi { }
                enum Kind implements ItemsApi { A { void x() { } }, B }
                void method() {
                    class Local implements ItemsApi { }
                    Runnable task = new Runnable() { public void run() { } };
                }
                static class Deeper {
                    class Deepest implements ItemsApi { }
                }
            }
            """;

        assertThat(MissingSupertypes.in(text, "com.example.web", Set.of("ItemsApi", "com.example.generated")))
            .containsExactlyEntriesOf(new java.util.TreeMap<>(Map.of(
                "com.example.web.Outer", set("com.example.generated.BaseMapper"),
                "com.example.web.Outer$Inner", set("ItemsApi"),
                "com.example.web.Outer$Item", set("ItemsApi"),
                "com.example.web.Outer$Kind", set("ItemsApi"),
                "com.example.web.Outer$Deeper$Deepest", set("ItemsApi"))));
    }

    @Test
    @DisplayName("finds nothing without missing types, for a type that only uses a missing type, or in the default package")
    void shouldFindNothingElse() {
        final String uses = "package a;\nclass Mapper { OrderDto map() { return null; } }\n";
        assertThat(MissingSupertypes.in(uses, "a", Set.of("OrderDto"))).isEmpty();
        assertThat(MissingSupertypes.in(uses, "a", Set.of())).isEmpty();
        assertThat(MissingSupertypes.in("class Plain implements OrdersApi { }", "", Set.of("OrdersApi")))
            .containsExactlyEntriesOf(Map.of("Plain", set("OrdersApi")));
        // a variable named record and a sealed interface with permits
        assertThat(MissingSupertypes.in("package a;\nsealed interface Shape extends OrdersApi permits Circle { }\n"
            + "class Circle implements Shape { int record = 1; }\n", "a", Set.of("OrdersApi", "Circle")))
            .containsExactlyEntriesOf(Map.of("a.Shape", set("OrdersApi")));
    }
}
