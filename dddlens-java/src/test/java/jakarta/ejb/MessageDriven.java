package jakarta.ejb;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Stand-in for the annotation of Jakarta Enterprise Beans in the tests. */
@Retention(RetentionPolicy.RUNTIME)
public @interface MessageDriven {

    /**
     * Activation configuration.
     *
     * @return the properties
     */
    ActivationConfigProperty[] activationConfig() default {};

    /**
     * Mapped name.
     *
     * @return the name
     */
    String mappedName() default "";
}
