package org.springframework.amqp.rabbit.annotation;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Stand-in for the annotation of Spring AMQP in the tests. */
@Retention(RetentionPolicy.RUNTIME)
public @interface Exchange {

    /**
     * Name, alias of {@link #name()}.
     *
     * @return the name
     */
    String value() default "";

    /**
     * Name.
     *
     * @return the name
     */
    String name() default "";

    /**
     * Type.
     *
     * @return the type
     */
    String type() default "direct";
}
