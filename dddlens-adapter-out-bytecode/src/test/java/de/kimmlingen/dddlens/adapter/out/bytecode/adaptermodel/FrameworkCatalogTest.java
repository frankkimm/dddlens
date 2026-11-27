package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("FrameworkCatalog")
class FrameworkCatalogTest {

    @Test
    @DisplayName("knows the types interfaces are recognised by, with binary or simple name")
    void shouldKnowTypesOfInterfaces() {
        assertThat(FrameworkCatalog.recognisesInterfaces("org.springframework.web.bind.annotation.RestController"))
            .isTrue();
        assertThat(FrameworkCatalog.recognisesInterfaces("GetMapping")).isTrue();
        assertThat(FrameworkCatalog.recognisesInterfaces("jakarta.ws.rs.Path")).isTrue();
        assertThat(FrameworkCatalog.recognisesInterfaces("KafkaListener")).isTrue();
        assertThat(FrameworkCatalog.recognisesInterfaces("org.springframework.web.client.RestTemplate")).isTrue();
        assertThat(FrameworkCatalog.recognisesInterfaces("JmsTemplate")).isTrue();
        assertThat(FrameworkCatalog.recognisesInterfaces("lombok.Getter")).isFalse();
        assertThat(FrameworkCatalog.recognisesInterfaces("Order")).isFalse();
    }
}
