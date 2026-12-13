package de.kimmlingen.dddlens.domain.deployment;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Definition of a delivery")
class DeliveryDefinitionTest {

    private static final DeliveryDefinition.Origin ORIGIN = new DeliveryDefinition.Origin("repo", "main",
        "apps/order.yaml", 3);

    @Test
    @DisplayName("normalises paths and takes the name as release unless one is given")
    void shouldNormalise() {
        final DeliveryDefinition.Source source = new DeliveryDefinition.Source("https://git.example.com/charts",
            null, "./charts/order/", List.of(new DeliveryDefinition.ValuesReference("values", "", "/test/v.yaml")),
            false, null);
        final DeliveryDefinition definition = new DeliveryDefinition("order-test",
            DeliveryDefinition.Kind.GENERATED, List.of(source), "shop-test", null, " ", ORIGIN, null);

        assertThat(source.ref()).isEqualTo("HEAD");
        assertThat(source.path()).isEqualTo("charts/order");
        assertThat(source.values().getFirst().path()).isEqualTo("test/v.yaml");
        assertThat(source.values().getFirst().ref()).isEqualTo("HEAD");
        assertThat(definition.releaseName()).isEqualTo("order-test");
        assertThat(definition.charts()).containsExactly(source);
        assertThat(definition.withParent("root").parent()).isEqualTo("root");
        assertThat(ORIGIN.place()).isEqualTo("apps/order.yaml:3");
        assertThat(new DeliveryDefinition.Origin(null, null, "a.yaml", 0).place()).isEqualTo("a.yaml");
    }

    @Test
    @DisplayName("counts no folder of further definitions and no source of values as chart")
    void shouldFindChartsOnly() {
        final DeliveryDefinition.Source values = new DeliveryDefinition.Source("repo", "main", null, null, false,
            "values");
        final DeliveryDefinition.Source folder = new DeliveryDefinition.Source("repo", "main", "apps", null, true,
            null);

        assertThat(new DeliveryDefinition("root", DeliveryDefinition.Kind.AGGREGATE, List.of(folder), null, null,
            null, ORIGIN, null).charts()).isEmpty();
        assertThat(new DeliveryDefinition("a", DeliveryDefinition.Kind.SINGLE, List.of(values), null, null, null,
            ORIGIN, null).charts()).isEmpty();
    }

    @Test
    @DisplayName("needs a name, a repository and a path of values")
    void shouldRefuseIncomplete() {
        assertThatThrownBy(() -> new DeliveryDefinition(" ", DeliveryDefinition.Kind.SINGLE, null, null, null, null,
            ORIGIN, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DeliveryDefinition.Source(null, null, null, null, false, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DeliveryDefinition.ValuesReference("repo", null, ""))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DeliveryDefinition.Origin("r", "m", "f", -1))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
