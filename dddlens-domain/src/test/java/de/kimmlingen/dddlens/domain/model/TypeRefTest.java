package de.kimmlingen.dddlens.domain.model;

import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("TypeRef")
class TypeRefTest {

    @Test
    @DisplayName("splits package and simple name, also for nested types")
    void shouldSplitNames() {
        assertThat(TypeRef.of("com.example.order.Order").simpleName()).isEqualTo("Order");
        assertThat(TypeRef.of("com.example.order.Order").packageName()).isEqualTo("com.example.order");
        assertThat(TypeRef.of("com.example.order.Order$Line").simpleName()).isEqualTo("Order.Line");
        assertThat(TypeRef.of("com.example.order.Order$Line").isNested()).isTrue();
        assertThat(TypeRef.of("Order").packageName()).isEmpty();
    }

    @Test
    @DisplayName("sorts by qualified name")
    void shouldSortByName() {
        final var sorted = new TreeSet<>(List.of(TypeRef.of("b.B"), TypeRef.of("a.Z"), TypeRef.of("a.A")));
        assertThat(sorted).extracting(TypeRef::qualifiedName).containsExactly("a.A", "a.Z", "b.B");
    }

    @Test
    @DisplayName("rejects blank names")
    void shouldRejectBlankName() {
        assertThatThrownBy(() -> TypeRef.of(" ")).isInstanceOf(IllegalArgumentException.class);
    }
}
