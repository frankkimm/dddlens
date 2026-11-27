package de.kimmlingen.dddlens.domain.system;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("PathTemplate")
class PathTemplateTest {

    @Test
    @DisplayName("writes every path parameter as {} and ignores parameter names and patterns")
    void shouldNormalizeParameters() {
        assertThat(PathTemplate.of("/orders/{id}/lines/{lineId: [0-9]+}").normalized())
            .isEqualTo("/orders/{}/lines/{}");
        assertThat(PathTemplate.of("/orders/{orderId}")).isEqualTo(PathTemplate.of("/orders/{id}"));
    }

    @Test
    @DisplayName("removes double, leading and trailing slashes and keeps upper and lower case")
    void shouldNormalizeSlashes() {
        assertThat(PathTemplate.of("orders//{id}/").normalized()).isEqualTo("/orders/{}");
        assertThat(PathTemplate.of(null).normalized()).isEqualTo("/");
        assertThat(PathTemplate.of("").toString()).isEqualTo("/");
        assertThat(PathTemplate.of("/Orders")).isNotEqualTo(PathTemplate.of("/orders"));
    }

    @Test
    @DisplayName("puts a prefix in front")
    void shouldApplyPrefix() {
        assertThat(PathTemplate.of("/api/", "/orders").normalized()).isEqualTo("/api/orders");
        assertThat(PathTemplate.of("api", "orders")).isEqualTo(PathTemplate.of("/api/orders"));
    }

    @Test
    @DisplayName("requires a leading slash in the normalized form")
    void shouldRejectInvalidForm() {
        assertThatThrownBy(() -> new PathTemplate("orders")).isInstanceOf(IllegalArgumentException.class);
    }
}
