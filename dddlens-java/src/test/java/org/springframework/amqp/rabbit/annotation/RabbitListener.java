package org.springframework.amqp.rabbit.annotation;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Stand-in for the annotation of Spring AMQP in the tests. */
@Retention(RetentionPolicy.RUNTIME)
public @interface RabbitListener {

    /**
     * Queues.
     *
     * @return the queues
     */
    String[] queues() default {};

    /**
     * Queues declared by the listener.
     *
     * @return the queues
     */
    Queue[] queuesToDeclare() default {};

    /**
     * Bindings declared by the listener.
     *
     * @return the bindings
     */
    QueueBinding[] bindings() default {};
}
