package de.kimmlingen.dddlens.domain.deployment;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Reference to an image")
class ImageRefTest {

    @Test
    @DisplayName("reads registry, repository, tag and digest")
    void shouldParseAllParts() {
        final ImageRef image = ImageRef.parse("registry.example.com:5000/shop/order:1.4.0@sha256:abc");

        assertThat(image.registry()).isEqualTo("registry.example.com:5000");
        assertThat(image.repository()).isEqualTo("shop/order");
        assertThat(image.tag()).isEqualTo("1.4.0");
        assertThat(image.digest()).isEqualTo("sha256:abc");
        assertThat(image.name()).isEqualTo("order");
        assertThat(image.nameWithState()).isEqualTo("shop/order:1.4.0@sha256:abc");
        assertThat(image.fixed()).isTrue();
    }

    @Test
    @DisplayName("takes the first part for a repository unless it looks like a host")
    void shouldKeepPathWithoutRegistry() {
        final ImageRef image = ImageRef.parse("shop/order");

        assertThat(image.registry()).isEmpty();
        assertThat(image.repository()).isEqualTo("shop/order");
        assertThat(image.tag()).isNull();
        assertThat(image.fixed()).isFalse();
        assertThat(ImageRef.parse("localhost/order:2").registry()).isEqualTo("localhost");
    }

    @Test
    @DisplayName("counts latest as no fixed state")
    void shouldRejectLatestAsFixed() {
        assertThat(ImageRef.parse("order:latest").fixed()).isFalse();
        assertThat(ImageRef.parse("order:LATEST").fixed()).isFalse();
    }

    @Test
    @DisplayName("matches names of artifacts ignoring case and underscores")
    void shouldMatchNames() {
        final ImageRef image = ImageRef.parse("registry.example.com/shop/order-service:1");

        assertThat(image.matches("order_service")).isTrue();
        assertThat(image.matches("shop/Order-Service")).isTrue();
        assertThat(image.matches("order")).isFalse();
        assertThat(image.matches(" ")).isFalse();
    }

    @Test
    @DisplayName("needs a repository")
    void shouldRefuseEmptyRepository() {
        assertThatThrownBy(() -> new ImageRef("", " ", null, null)).isInstanceOf(IllegalArgumentException.class);
    }
}
