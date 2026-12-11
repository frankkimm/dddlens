package org.springframework.amqp.rabbit.annotation;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Stand-in for the annotation of Spring AMQP in the tests. */
@Retention(RetentionPolicy.RUNTIME)
public @interface QueueBinding {

    /**
     * Queue.
     *
     * @return the queue
     */
    Queue value();

    /**
     * Exchange.
     *
     * @return the exchange
     */
    Exchange exchange();

    /**
     * Routing keys.
     *
     * @return the keys
     */
    String[] key() default {};
}
