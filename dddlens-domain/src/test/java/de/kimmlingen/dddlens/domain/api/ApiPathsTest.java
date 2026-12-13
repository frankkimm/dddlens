package de.kimmlingen.dddlens.domain.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ApiPathsTest {

    @Test
    @DisplayName("Gleiche Operation trotz anderer Platzhalter-Namen und Schrägstriche")
    void shouldMatchDespitePlaceholderNames() {
        assertThat(ApiPaths.sameOperation("GET /orders/{orderId}", "get /orders/{id}/")).isTrue();
        assertThat(ApiPaths.sameOperation("GET /orders/{id}", "GET /orders/:id")).isTrue();
    }

    @Test
    @DisplayName("Ein Präfix der Anwendung oder eines Gateways stört nicht")
    void shouldMatchWithPrefix() {
        assertThat(ApiPaths.sameOperation("GET /api/orders/{id}", "GET /orders/{id}")).isTrue();
        assertThat(ApiPaths.sameOperation("GET /orders", "GET /shop/api/orders")).isTrue();
    }

    @Test
    @DisplayName("Andere Methode, anderer Pfad oder nur die Wurzel passen nicht")
    void shouldRejectOtherOperations() {
        assertThat(ApiPaths.sameOperation("POST /orders", "GET /orders")).isFalse();
        assertThat(ApiPaths.sameOperation("GET /orders/{id}", "GET /orders")).isFalse();
        assertThat(ApiPaths.sameOperation("GET /myorders", "GET /orders")).isFalse();
        assertThat(ApiPaths.sameOperation("GET /", "GET /orders")).isFalse();
        assertThat(ApiPaths.sameOperation(null, "GET /orders")).isFalse();
    }
}
