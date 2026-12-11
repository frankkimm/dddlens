package org.springframework.kafka.annotation;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Stand-in for the annotation of Spring Kafka in the tests. */
@Retention(RetentionPolicy.RUNTIME)
public @interface KafkaHandler {
}
