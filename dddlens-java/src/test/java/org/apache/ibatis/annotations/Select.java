package org.apache.ibatis.annotations;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Stand-in for the annotation of MyBatis in the tests. */
@Retention(RetentionPolicy.RUNTIME)
public @interface Select {

    /**
     * Statement.
     *
     * @return the statement
     */
    String[] value();
}
