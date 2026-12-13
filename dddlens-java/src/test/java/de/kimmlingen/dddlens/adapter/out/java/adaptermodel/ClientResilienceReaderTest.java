package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.domain.adapter.ClientResilience;
import java.time.Duration;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.annotation.AnnotationDescription;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.description.type.TypeDescription;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ClientResilienceReaderTest {

    private static TypeDescription annotationType(final String name) {
        return new ByteBuddy().makeAnnotation().name(name).make().getTypeDescription();
    }

    private static TypeDescription annotationType(final String name, final String property, final Class<?> type) {
        return new ByteBuddy().makeAnnotation().name(name).defineMethod(property, type, Visibility.PUBLIC)
            .withoutCode().make().getTypeDescription();
    }

    private static TypeDescription client(final AnnotationDescription... annotations) {
        return new ByteBuddy().makeInterface().name("com.example.PaymentClient").annotateType(annotations)
            .make().getTypeDescription();
    }

    @Test
    @DisplayName("reads retries and time limit of MicroProfile Fault Tolerance with their values")
    void shouldReadMicroProfile() {
        final AnnotationDescription retry = AnnotationDescription.Builder.ofType(annotationType(
            "org.eclipse.microprofile.faulttolerance.Retry", "maxRetries", int.class)).define("maxRetries", 5)
            .build();
        final AnnotationDescription timeout = AnnotationDescription.Builder.ofType(annotationType(
            "org.eclipse.microprofile.faulttolerance.Timeout", "value", long.class)).define("value", 2500L).build();

        final ClientResilience read = ClientResilienceReader.of(client(retry, timeout));

        assertThat(read.retries()).isEqualTo(5);
        assertThat(read.timeout()).isEqualTo(Duration.ofMillis(2500));
        assertThat(read.retrying()).isTrue();
    }

    @Test
    @DisplayName("takes the defaults of Resilience4j and Spring Retry and nothing without annotations")
    void shouldTakeTheDefaults() {
        final ClientResilience resilience4j = ClientResilienceReader.of(client(
            AnnotationDescription.Builder.ofType(annotationType("io.github.resilience4j.retry.annotation.Retry"))
                .build(),
            AnnotationDescription.Builder.ofType(annotationType(
                "io.github.resilience4j.timelimiter.annotation.TimeLimiter")).build()));
        final ClientResilience spring = ClientResilienceReader.of(client(AnnotationDescription.Builder.ofType(
            annotationType("org.springframework.retry.annotation.Retryable")).build()));

        assertThat(resilience4j).isEqualTo(new ClientResilience(2, Duration.ofSeconds(1)));
        assertThat(spring.retries()).isEqualTo(2);
        assertThat(ClientResilienceReader.of(client())).isEqualTo(ClientResilience.NONE);
        assertThat(new ClientResilience(-1, Duration.ZERO)).isEqualTo(ClientResilience.NONE);
        assertThat(new ClientResilience(null, Duration.ofSeconds(2)).or(new ClientResilience(1, Duration.ofSeconds(
            5)))).isEqualTo(new ClientResilience(1, Duration.ofSeconds(2)));
        assertThat(ClientResilience.NONE.or(null)).isSameAs(ClientResilience.NONE);
    }
}
