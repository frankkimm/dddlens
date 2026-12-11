package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("JavaTechnologies")
class JavaTechnologiesTest {

    @Test
    @DisplayName("knows the types interfaces are recognised by, with binary or simple name")
    void shouldKnowTypesOfInterfaces() {
        assertThat(JavaTechnologies.recognises(JavaTechnologies.shipped(), "org.springframework.web.bind.annotation.RestController"))
            .isTrue();
        assertThat(JavaTechnologies.recognises(JavaTechnologies.shipped(), "GetMapping")).isTrue();
        assertThat(JavaTechnologies.recognises(JavaTechnologies.shipped(), "jakarta.ws.rs.Path")).isTrue();
        assertThat(JavaTechnologies.recognises(JavaTechnologies.shipped(), "KafkaListener")).isTrue();
        assertThat(JavaTechnologies.recognises(JavaTechnologies.shipped(), "org.springframework.web.client.RestTemplate")).isTrue();
        assertThat(JavaTechnologies.recognises(JavaTechnologies.shipped(), "JmsTemplate")).isTrue();
        assertThat(JavaTechnologies.recognises(JavaTechnologies.shipped(), "lombok.Getter")).isFalse();
        assertThat(JavaTechnologies.recognises(JavaTechnologies.shipped(), "Order")).isFalse();
    }
}
