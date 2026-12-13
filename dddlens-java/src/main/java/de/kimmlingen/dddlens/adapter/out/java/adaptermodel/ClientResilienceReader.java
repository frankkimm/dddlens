package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.domain.adapter.ClientResilience;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import net.bytebuddy.description.annotation.AnnotationDescription;
import net.bytebuddy.description.annotation.AnnotationList;
import net.bytebuddy.description.enumeration.EnumerationDescription;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.type.TypeDescription;

/**
 * Reads what a client does itself when a call fails or takes long from its annotations and those of its methods:
 * {@code @Retry} and {@code @Timeout} of MicroProfile Fault Tolerance, {@code @Retry} and {@code @TimeLimiter} of
 * Resilience4j and {@code @Retryable} of Spring Retry. A value the class file leaves out takes the default of the
 * library.
 */
final class ClientResilienceReader {

    private static final String MICROPROFILE = "org.eclipse.microprofile.faulttolerance.";

    private static final String RESILIENCE4J_RETRY = "io.github.resilience4j.retry.annotation.Retry";

    private static final String RESILIENCE4J_TIME = "io.github.resilience4j.timelimiter.annotation.TimeLimiter";

    private static final String SPRING_RETRY = "org.springframework.retry.annotation.Retryable";

    /** Repetitions of MicroProfile without {@code maxRetries}. */
    private static final int DEFAULT_RETRIES = 3;

    /** Repetitions of Resilience4j and Spring Retry: three attempts in all. */
    private static final int DEFAULT_ATTEMPTS = 3;

    /** Time limit of MicroProfile and Resilience4j without a value. */
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(1);

    private ClientResilienceReader() {
    }

    /**
     * Reads the resilience of a client: that of its type, completed by that of its methods.
     *
     * @param client the client type
     * @return the resilience; {@link ClientResilience#NONE} without annotations
     */
    static ClientResilience of(final TypeDescription client) {
        ClientResilience result = read(annotations(client));
        try {
            for (final MethodDescription method : client.getDeclaredMethods()) {
                result = result.or(read(method.getDeclaredAnnotations()));
            }
        } catch (final IllegalStateException | IllegalArgumentException e) {
            // methods that cannot be read add nothing
        }
        return result;
    }

    private static AnnotationList annotations(final TypeDescription type) {
        try {
            return type.getDeclaredAnnotations();
        } catch (final IllegalStateException | IllegalArgumentException e) {
            return new AnnotationList.Empty();
        }
    }

    private static ClientResilience read(final AnnotationList annotations) {
        Integer retries = null;
        Duration timeout = null;
        for (final AnnotationDescription annotation : annotations) {
            final String name = annotation.getAnnotationType().getName();
            if ((MICROPROFILE + "Retry").equals(name)) {
                retries = number(annotation, "maxRetries", DEFAULT_RETRIES).intValue();
            } else if (RESILIENCE4J_RETRY.equals(name)) {
                retries = DEFAULT_ATTEMPTS - 1;
            } else if (SPRING_RETRY.equals(name)) {
                retries = number(annotation, "maxAttempts", DEFAULT_ATTEMPTS).intValue() - 1;
            } else if ((MICROPROFILE + "Timeout").equals(name)) {
                timeout = Duration.of(number(annotation, "value", DEFAULT_TIMEOUT.toMillis()).longValue(),
                    unit(annotation));
            } else if (RESILIENCE4J_TIME.equals(name)) {
                timeout = DEFAULT_TIMEOUT;
            }
        }
        return new ClientResilience(retries, timeout);
    }

    private static Number number(final AnnotationDescription annotation, final String property,
            final Number fallback) {
        try {
            final Object value = annotation.getValue(property).resolve();
            return value instanceof Number number ? number : fallback;
        } catch (final IllegalStateException | IllegalArgumentException e) {
            return fallback;
        }
    }

    private static ChronoUnit unit(final AnnotationDescription annotation) {
        try {
            final Object value = annotation.getValue("unit").resolve();
            if (value instanceof EnumerationDescription unit) {
                return ChronoUnit.valueOf(unit.getValue().toUpperCase(Locale.ROOT));
            }
        } catch (final IllegalStateException | IllegalArgumentException e) {
            // the default unit of MicroProfile
        }
        return ChronoUnit.MILLIS;
    }
}
