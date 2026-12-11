package org.springframework.kafka.annotation;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Stand-in for the annotation of Spring Kafka in the tests: only its name and values are read. */
@Retention(RetentionPolicy.RUNTIME)
public @interface KafkaListener {

    /**
     * Topics.
     *
     * @return the topics
     */
    String[] topics() default {};

    /**
     * Topic pattern.
     *
     * @return the pattern
     */
    String topicPattern() default "";
}
