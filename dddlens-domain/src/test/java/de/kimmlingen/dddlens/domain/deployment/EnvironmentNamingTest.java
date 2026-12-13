package de.kimmlingen.dddlens.domain.deployment;

import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Naming of environments")
class EnvironmentNamingTest {

    @Test
    @DisplayName("names the environment after the namespace by default")
    void shouldUseNamespace() {
        final Environment environment = EnvironmentNaming.DEFAULT.environment("shop-test", "order-test", "east");

        assertThat(environment.id()).isEqualTo("shop-test");
        assertThat(environment.namespace()).isEqualTo("shop-test");
        assertThat(environment.cluster()).isEqualTo("east");
        assertThat(EnvironmentNaming.DEFAULT.environment(null, "order", null).id()).isEqualTo("default");
    }

    @Test
    @DisplayName("joins the named groups of the pattern in their order")
    void shouldJoinGroups() {
        final EnvironmentNaming naming = new EnvironmentNaming(
            Pattern.compile("shop-(?<stage>[a-z]+)(?:-(?<slot>\\d+))?"), EnvironmentNaming.Basis.NAMESPACE);

        assertThat(naming.environment("shop-test-2", "order", null).id()).isEqualTo("test-2");
        assertThat(naming.environment("shop-test-2", "order", null).parts()).containsExactly("test", "2");
        assertThat(naming.environment("shop-prod", "order", null).id()).isEqualTo("prod");
        assertThat(naming.environment("other", "order", null).id()).isEqualTo("other");
    }

    @Test
    @DisplayName("applies the pattern to the name of the definition if asked to")
    void shouldUseDefinition() {
        final EnvironmentNaming naming = new EnvironmentNaming(Pattern.compile("[a-z]+-(?<stage>[a-z]+)"),
            EnvironmentNaming.Basis.DEFINITION);

        assertThat(naming.environment("shop", "order-test", null).id()).isEqualTo("test");
        assertThat(naming.environment("shop", "order-test", null).namespace()).isEqualTo("shop");
    }

    @Test
    @DisplayName("sorts environments by their parts, numbers by value")
    void shouldSortByParts() {
        final Environment test2 = new Environment("test-2", List.of("test", "2"), "a", null);
        final Environment test10 = new Environment("test-10", List.of("test", "10"), "b", null);
        final Environment prod = new Environment("prod", null, "c", null);

        assertThat(List.of(test2, prod, test10).stream().sorted()).containsExactly(prod, test2, test10);
    }
}
