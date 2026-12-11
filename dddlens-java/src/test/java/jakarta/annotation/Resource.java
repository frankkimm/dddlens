package jakarta.annotation;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Stand-in for the annotation of Jakarta Annotations in the tests. */
@Retention(RetentionPolicy.RUNTIME)
public @interface Resource {

    /**
     * Lookup name.
     *
     * @return the name
     */
    String lookup() default "";

    /**
     * Name.
     *
     * @return the name
     */
    String name() default "";
}
