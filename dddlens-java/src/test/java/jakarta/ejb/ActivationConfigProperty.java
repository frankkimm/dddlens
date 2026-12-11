package jakarta.ejb;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Stand-in for the annotation of Jakarta Enterprise Beans in the tests. */
@Retention(RetentionPolicy.RUNTIME)
public @interface ActivationConfigProperty {

    /**
     * Name.
     *
     * @return the name
     */
    String propertyName();

    /**
     * Value.
     *
     * @return the value
     */
    String propertyValue();
}
