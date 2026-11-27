package de.kimmlingen.dddlens.domain.adapter;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("HttpEndpoint and Operation")
class HttpEndpointTest {

    @Test
    @DisplayName("joins type path and method path with one slash")
    void shouldJoinPaths() {
        assertThat(new HttpEndpoint("get", "/orders", "/{id}").path()).isEqualTo("/orders/{id}");
        assertThat(new HttpEndpoint("GET", "/orders/", "{id}").path()).isEqualTo("/orders/{id}");
        assertThat(new HttpEndpoint("GET", "orders", null).path()).isEqualTo("/orders");
        assertThat(new HttpEndpoint("GET", "", "/{id}").path()).isEqualTo("/{id}");
        assertThat(new HttpEndpoint("GET", null, null).path()).isEqualTo("/");
    }

    @Test
    @DisplayName("turns the method into upper case and rejects a blank one")
    void shouldNormalizeMethod() {
        assertThat(new HttpEndpoint(" post ", "/a", "").method()).isEqualTo("POST");
        assertThatThrownBy(() -> new HttpEndpoint(" ", "/a", "")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new HttpEndpoint(null, "/a", "")).isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("replaces the type path")
    void shouldReplaceTypePath() {
        final HttpEndpoint endpoint = new HttpEndpoint("GET", "/orders", "/{id}");

        assertThat(endpoint.withTypePath("/internal/orders").path()).isEqualTo("/internal/orders/{id}");
    }

    @Test
    @DisplayName("keeps operations without endpoint unchanged when the type path is replaced")
    void shouldKeepOperationWithoutEndpoint() {
        final Operation plain = new Operation("find", "Order", List.of());
        final Operation http = new Operation("find", "Order", List.of(), new HttpEndpoint("GET", "/a", "/{id}"));

        assertThat(plain.endpoint()).isEmpty();
        assertThat(plain.withTypePath("/b")).isSameAs(plain);
        assertThat(http.withTypePath("/b").endpoint()).get().extracting(HttpEndpoint::path).isEqualTo("/b/{id}");
    }
}
